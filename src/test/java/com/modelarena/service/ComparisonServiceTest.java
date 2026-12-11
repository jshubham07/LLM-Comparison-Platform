package com.modelarena.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.time.Duration;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import com.modelarena.config.ModelRuntimeRegistry;
import com.modelarena.dto.ComparisonEvent;
import com.modelarena.model.ExecutionStatus;
import com.modelarena.model.ModelAvailability;
import com.modelarena.model.ModelDefinition;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.prompt.Prompt;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

class ComparisonServiceTest {

    @Test
    void fansOutTheExactPromptToAllFourModelsConcurrentlyAndMeasuresTheirOrder() throws Exception {
        String exactPrompt = "  keep this prompt byte-for-byte  ";
        CountDownLatch subscriptions = new CountDownLatch(4);
        AtomicReference<Prompt> observedPrompt = new AtomicReference<>();
        List<String> ids = List.of("gemini", "gpt-oss", "qwen", "deepseek");
        List<Long> firstTextDelayMs = List.of(25L, 100L, 180L, 260L);
        List<ChatModel> clients = ids.stream().map(id -> mock(ChatModel.class)).toList();

        for (int i = 0; i < clients.size(); i++) {
            int index = i;
            when(clients.get(i).stream(any(Prompt.class))).thenAnswer(invocation -> {
                observedPrompt.compareAndSet(null, invocation.getArgument(0));
                return Flux.defer(() -> {
                    subscriptions.countDown();
                    if (index == 0) {
                        return Flux.concat(
                                Mono.delay(Duration.ofMillis(firstTextDelayMs.get(index))).map(ignored -> response("early")),
                                Mono.delay(Duration.ofMillis(330)).map(ignored -> response(" tail")));
                    }
                    return Mono.delay(Duration.ofMillis(firstTextDelayMs.get(index)))
                            .map(ignored -> response("answer-" + ids.get(index))).flux();
                });
            });
        }

        ComparisonService service = service(ids, clients);
        List<ComparisonEvent> events = service.streamComparison(exactPrompt)
                .collectList().block(Duration.ofSeconds(5));

        assertThat(events).isNotNull();
        assertThat(subscriptions.await(1, TimeUnit.SECONDS)).isTrue();
        assertThat(observedPrompt.get().getInstructions().getFirst().getText()).isEqualTo(exactPrompt);
        ComparisonEvent completed = events.stream().filter(event -> event.summary() != null).findFirst().orElseThrow();
        assertThat(completed.summary().firstTextRanking()).containsExactly("gemini", "gpt-oss", "qwen", "deepseek");
        assertThat(completed.summary().completionRanking()).containsExactly("gpt-oss", "qwen", "deepseek", "gemini");
        assertThat(completed.summary().fastestFirstResponseModelId()).isEqualTo("gemini");
        assertThat(completed.summary().fastestCompletionModelId()).isEqualTo("gpt-oss");
        assertThat(completed.summary().slowestCompletionModelId()).isEqualTo("gemini");

        var gemini = completed.summary().results().stream().filter(result -> result.modelId().equals("gemini")).findFirst().orElseThrow();
        assertThat(gemini.status()).isEqualTo(ExecutionStatus.COMPLETED);
        assertThat(gemini.response()).isEqualTo("early tail");
        assertThat(gemini.timeToFirstTextMs()).isNotNull().isGreaterThanOrEqualTo(0);
        assertThat(gemini.totalResponseTimeMs()).isGreaterThan(gemini.timeToFirstTextMs());
        assertThat(gemini.completionOrder()).isEqualTo(4);
        assertThat(gemini.firstTextOrder()).isEqualTo(1);
    }

    @Test
    void oneFailedProviderDoesNotStopOtherModelsAndFailureIsExcludedFromRankings() {
        List<String> ids = List.of("gemini", "gpt-oss", "qwen", "deepseek");
        List<ChatModel> clients = ids.stream().map(id -> mock(ChatModel.class)).toList();
        when(clients.get(0).stream(any(Prompt.class))).thenReturn(Flux.error(new IllegalStateException("provider down")));
        for (int i = 1; i < clients.size(); i++) {
            when(clients.get(i).stream(any(Prompt.class))).thenReturn(Flux.just(response("ok-" + i)));
        }

        List<ComparisonEvent> events = service(ids, clients).streamComparison("parallel please")
                .collectList().block(Duration.ofSeconds(5));

        ComparisonEvent completed = events.stream().filter(event -> event.summary() != null).findFirst().orElseThrow();
        assertThat(completed.summary().results()).filteredOn(result -> result.status() == ExecutionStatus.COMPLETED).hasSize(3);
        assertThat(completed.summary().results()).filteredOn(result -> result.status() == ExecutionStatus.FAILED).hasSize(1);
        assertThat(completed.summary().firstTextRanking()).doesNotContain("gemini");
        assertThat(completed.summary().completionRanking()).doesNotContain("gemini");
        assertThat(events).anySatisfy(event -> {
            if (event.eventType().name().equals("MODEL_FAILED")) {
                assertThat(event.error()).doesNotContain("provider down");
                assertThat(event.status()).isEqualTo(ExecutionStatus.FAILED);
            }
        });
    }

    @Test
    void emitsStructuredLifecycleAndChunkEvents() {
        List<String> ids = List.of("gemini", "gpt-oss", "qwen", "deepseek");
        List<ChatModel> clients = ids.stream().map(id -> mock(ChatModel.class)).toList();
        clients.forEach(client -> when(client.stream(any(Prompt.class))).thenReturn(Flux.just(response("streamed text"))));

        List<ComparisonEvent> events = service(ids, clients).streamComparison("a task")
                .collectList().block(Duration.ofSeconds(5));

        assertThat(events).isNotNull();
        assertThat(events.getFirst().eventType().name()).isEqualTo("RUN_STARTED");
        assertThat(events).extracting(event -> event.eventType().name())
                .contains("MODEL_STARTED", "MODEL_CHUNK", "MODEL_COMPLETED", "RUN_COMPLETED");
        assertThat(events.stream().filter(event -> event.eventType().name().equals("MODEL_CHUNK")))
                .allSatisfy(event -> {
                    assertThat(event.runId()).isNotBlank();
                    assertThat(event.modelId()).isNotBlank();
                    assertThat(event.timestamp()).isNotNull();
                    assertThat(event.chunk()).isEqualTo("streamed text");
                });
    }

    private static ComparisonService service(List<String> ids, List<ChatModel> clients) {
        List<ModelDefinition> definitions = java.util.stream.IntStream.range(0, ids.size())
                .mapToObj(index -> new ModelDefinition(ids.get(index), ids.get(index), "Test provider", "test-model",
                        ModelAvailability.CONFIGURED, "Configured", clients.get(index)))
                .toList();
        return new ComparisonService(new ModelRuntimeRegistry(definitions, Duration.ofSeconds(4)));
    }

    private static ChatResponse response(String text) {
        return new ChatResponse(List.of(new Generation(new AssistantMessage(text))));
    }
}
