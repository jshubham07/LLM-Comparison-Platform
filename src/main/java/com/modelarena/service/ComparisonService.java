package com.modelarena.service;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.stream.Collectors;

import com.modelarena.config.ModelRuntimeRegistry;
import com.modelarena.dto.ComparisonEvent;
import com.modelarena.dto.ComparisonSummary;
import com.modelarena.model.ComparisonEventType;
import com.modelarena.model.ExecutionStatus;
import com.modelarena.model.ModelAvailability;
import com.modelarena.model.ModelDefinition;
import com.modelarena.model.ModelResult;
import org.springframework.ai.chat.metadata.Usage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import reactor.core.scheduler.Schedulers;

@Service
public class ComparisonService {
    private final ModelRuntimeRegistry registry;

    public ComparisonService(ModelRuntimeRegistry registry) {
        this.registry = registry;
    }

    public Flux<ComparisonEvent> streamComparison(String prompt) {
        String runId = UUID.randomUUID().toString();
        Instant startedAt = Instant.now();
        long dispatchNanos = System.nanoTime();
        AtomicInteger firstTextSequence = new AtomicInteger();
        AtomicInteger completionSequence = new AtomicInteger();
        ConcurrentHashMap<String, ModelRun> runs = new ConcurrentHashMap<>();

        List<Flux<ComparisonEvent>> modelStreams = new ArrayList<>();
        for (ModelDefinition definition : registry.models()) {
            ModelRun modelRun = new ModelRun(definition);
            runs.put(definition.id(), modelRun);
            modelStreams.add(executeModel(runId, prompt, definition, modelRun, dispatchNanos,
                    firstTextSequence, completionSequence));
        }

        ComparisonEvent runStarted = event(runId, null, ComparisonEventType.RUN_STARTED,
                startedAt, 0L, null, null, null, null, null, null);

        return Flux.concat(
                Flux.just(runStarted),
                Flux.merge(modelStreams),
                Mono.fromSupplier(() -> completedEvent(runId, dispatchNanos, runs)));
    }

    private Flux<ComparisonEvent> executeModel(
            String runId,
            String prompt,
            ModelDefinition definition,
            ModelRun run,
            long dispatchNanos,
            AtomicInteger firstTextSequence,
            AtomicInteger completionSequence) {

        if (definition.availability() != ModelAvailability.CONFIGURED || definition.chatModel() == null) {
            ExecutionStatus status = definition.availability() == ModelAvailability.DISABLED
                    ? ExecutionStatus.DISABLED : ExecutionStatus.NOT_CONFIGURED;
            run.finish(status, null, elapsedMs(dispatchNanos), null, definition.availabilityMessage(), null);
            return Flux.just(event(runId, definition.id(), ComparisonEventType.MODEL_FAILED,
                    Instant.now(), elapsedMs(dispatchNanos), null, null, null, status,
                    definition.availabilityMessage(), null));
        }

        return Flux.defer(() -> {
            run.markStarted(Instant.now());
            ComparisonEvent started = event(runId, definition.id(), ComparisonEventType.MODEL_STARTED,
                    run.startedAt, elapsedMs(dispatchNanos), null, null, null,
                    ExecutionStatus.RUNNING, null, null);

            Flux<ComparisonEvent> chunks = safeModelStream(definition.chatModel(), prompt)
                    .timeout(registry.requestTimeout())
                    .subscribeOn(Schedulers.boundedElastic())
                    .handle((response, sink) -> {
                        String text = visibleText(response);
                        updateUsage(run, response);
                        if (StringUtils.hasText(text)) {
                            run.response.append(text);
                            Integer order = run.firstTextOrder;
                            if (order == null) {
                                synchronized (run) {
                                    if (run.firstTextOrder == null) {
                                        run.firstTextOrder = firstTextSequence.incrementAndGet();
                                        run.timeToFirstTextMs = elapsedMs(dispatchNanos);
                                    }
                                    order = run.firstTextOrder;
                                }
                            }
                            run.status = ExecutionStatus.STREAMING;
                            sink.next(event(runId, definition.id(), ComparisonEventType.MODEL_CHUNK,
                                    Instant.now(), elapsedMs(dispatchNanos), text, order, null,
                                    ExecutionStatus.STREAMING, null, run.usage.get()));
                        }
                    });

            Mono<ComparisonEvent> complete = Mono.fromSupplier(() -> {
                if (!StringUtils.hasText(run.response.toString())) {
                    throw new EmptyModelResponseException();
                }
                Instant completedAt = Instant.now();
                long totalMs = elapsedMs(dispatchNanos);
                int order = completionSequence.incrementAndGet();
                run.finish(ExecutionStatus.COMPLETED, completedAt, totalMs, order, null, run.usage.get());
                return event(runId, definition.id(), ComparisonEventType.MODEL_COMPLETED,
                        completedAt, totalMs, null, run.firstTextOrder, order,
                        ExecutionStatus.COMPLETED, null, run.usage.get());
            });

            return Flux.concat(Flux.just(started), chunks, complete.flux())
                    .onErrorResume(error -> {
                        Instant failedAt = Instant.now();
                        long elapsed = elapsedMs(dispatchNanos);
                        String message = error instanceof EmptyModelResponseException
                                ? "The provider returned an empty response."
                                : safeErrorMessage(error, definition.provider());
                        run.finish(ExecutionStatus.FAILED, failedAt, elapsed, null, message, run.usage.get());
                        return Flux.just(event(runId, definition.id(), ComparisonEventType.MODEL_FAILED,
                                failedAt, elapsed, null, run.firstTextOrder, null,
                                ExecutionStatus.FAILED, message, run.usage.get()));
                    });
        });
    }

    private static Flux<ChatResponse> safeModelStream(ChatModel model, String prompt) {
        return Flux.defer(() -> model.stream(new Prompt(prompt)));
    }

    private static String visibleText(ChatResponse response) {
        if (response == null || response.getResults() == null) return "";
        return response.getResults().stream()
                .map(generation -> generation.getOutput() == null ? null : generation.getOutput().getText())
                .filter(StringUtils::hasText)
                .collect(Collectors.joining());
    }

    private static void updateUsage(ModelRun run, ChatResponse response) {
        if (response.getMetadata() == null) return;
        Usage usage = response.getMetadata().getUsage();
        if (usage == null) return;
        Integer promptTokens = usage.getPromptTokens();
        Integer completionTokens = usage.getCompletionTokens();
        Integer totalTokens = usage.getTotalTokens();
        if ((promptTokens != null && promptTokens > 0)
                || (completionTokens != null && completionTokens > 0)
                || (totalTokens != null && totalTokens > 0)) {
            run.usage.set(new UsageSnapshot(promptTokens, completionTokens, totalTokens));
        }
    }

    private static String safeErrorMessage(Throwable error, String provider) {
        Throwable cause = error;
        while (cause.getCause() != null && cause != cause.getCause()) cause = cause.getCause();
        String type = cause.getClass().getSimpleName().toLowerCase();
        String details = String.valueOf(cause.getMessage()).toLowerCase();
        if (type.contains("timeout") || details.contains("timed out")) {
            return provider.startsWith("Ollama")
                    ? "Ollama did not respond before the timeout. Check that the local model is running."
                    : "The provider did not respond before the timeout.";
        }
        if (type.contains("connect") || type.contains("unknownhost") || details.contains("connection refused")) {
            return provider.startsWith("Ollama")
                    ? "Could not reach Ollama. Start Ollama and confirm the model is installed."
                    : "Could not connect to the provider. Check the network and provider availability.";
        }
        if (details.contains("429") || details.contains("rate limit")) {
            return "The provider rate limit was reached. Try again after the limit resets.";
        }
        if (details.contains("401") || details.contains("403") || details.contains("unauthorized")) {
            return "The provider rejected the credentials or model access. Check the provider configuration.";
        }
        if (provider.startsWith("Ollama") && details.contains("model")) {
            return "Ollama could not load this model. Check the model name and run the Ollama pull command.";
        }
        return "Generation failed. Check provider configuration, model access, rate limits, and local logs.";
    }

    private ComparisonEvent completedEvent(String runId, long dispatchNanos,
                                          ConcurrentHashMap<String, ModelRun> runs) {
        List<ModelResult> results = registry.models().stream()
                .map(definition -> runs.get(definition.id()).toResult())
                .toList();
        List<ModelResult> firstRanked = results.stream()
                .filter(result -> result.status() == ExecutionStatus.COMPLETED && result.firstTextOrder() != null)
                .sorted(Comparator.comparing(ModelResult::firstTextOrder))
                .toList();
        List<ModelResult> completionRanked = results.stream()
                .filter(result -> result.status() == ExecutionStatus.COMPLETED && result.completionOrder() != null)
                .sorted(Comparator.comparing(ModelResult::completionOrder))
                .toList();
        ComparisonSummary summary = new ComparisonSummary(
                runId,
                firstRanked.isEmpty() ? null : firstRanked.getFirst().modelId(),
                completionRanked.isEmpty() ? null : completionRanked.getFirst().modelId(),
                completionRanked.isEmpty() ? null : completionRanked.getLast().modelId(),
                firstRanked.stream().map(ModelResult::modelId).toList(),
                completionRanked.stream().map(ModelResult::modelId).toList(),
                results);
        return event(runId, null, ComparisonEventType.RUN_COMPLETED, Instant.now(),
                elapsedMs(dispatchNanos), null, null, null, null, null, null, summary);
    }

    private static ComparisonEvent event(String runId, String modelId, ComparisonEventType type,
                                         Instant timestamp, Long elapsedMs, String chunk,
                                         Integer firstTextOrder, Integer completionOrder,
                                         ExecutionStatus status, String error, UsageSnapshot usage) {
        return event(runId, modelId, type, timestamp, elapsedMs, chunk, firstTextOrder,
                completionOrder, status, error, usage, null);
    }

    private static ComparisonEvent event(String runId, String modelId, ComparisonEventType type,
                                         Instant timestamp, Long elapsedMs, String chunk,
                                         Integer firstTextOrder, Integer completionOrder,
                                         ExecutionStatus status, String error, UsageSnapshot usage,
                                         ComparisonSummary summary) {
        return new ComparisonEvent(runId, modelId, type, timestamp, elapsedMs, chunk,
                firstTextOrder, completionOrder, status, error,
                usage == null ? null : usage.promptTokens(),
                usage == null ? null : usage.completionTokens(),
                usage == null ? null : usage.totalTokens(), summary);
    }

    private static long elapsedMs(long startNanos) {
        return (System.nanoTime() - startNanos) / 1_000_000L;
    }

    private static final class ModelRun {
        private final ModelDefinition definition;
        private final StringBuffer response = new StringBuffer();
        private final AtomicReference<UsageSnapshot> usage = new AtomicReference<>();
        private volatile ExecutionStatus status = ExecutionStatus.WAITING;
        private volatile Instant startedAt;
        private volatile Instant completedAt;
        private volatile Long timeToFirstTextMs;
        private volatile Long totalResponseTimeMs;
        private volatile Integer firstTextOrder;
        private volatile Integer completionOrder;
        private volatile String error;

        private ModelRun(ModelDefinition definition) { this.definition = definition; }
        private void markStarted(Instant timestamp) {
            startedAt = timestamp;
            status = ExecutionStatus.RUNNING;
        }
        private void finish(ExecutionStatus nextStatus, Instant completedAt, long totalMs,
                            Integer order, String error, UsageSnapshot usage) {
            this.status = nextStatus;
            this.completedAt = completedAt;
            this.totalResponseTimeMs = totalMs;
            this.completionOrder = order;
            this.error = error;
            if (usage != null) this.usage.set(usage);
        }
        private ModelResult toResult() {
            UsageSnapshot tokenUsage = usage.get();
            return new ModelResult(definition.id(), definition.name(), status, startedAt, completedAt,
                    timeToFirstTextMs, totalResponseTimeMs, firstTextOrder, completionOrder,
                    response.toString(), error,
                    tokenUsage == null ? null : tokenUsage.promptTokens(),
                    tokenUsage == null ? null : tokenUsage.completionTokens(),
                    tokenUsage == null ? null : tokenUsage.totalTokens());
        }
    }

    private record UsageSnapshot(Integer promptTokens, Integer completionTokens, Integer totalTokens) { }
    private static final class EmptyModelResponseException extends RuntimeException { }
}
