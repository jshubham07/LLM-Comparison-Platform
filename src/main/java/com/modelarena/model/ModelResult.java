package com.modelarena.model;

import java.time.Instant;

public record ModelResult(
        String modelId,
        String modelName,
        ExecutionStatus status,
        Instant requestStartedAt,
        Instant completedAt,
        Long timeToFirstTextMs,
        Long totalResponseTimeMs,
        Integer firstTextOrder,
        Integer completionOrder,
        String response,
        String error,
        Integer promptTokens,
        Integer completionTokens,
        Integer totalTokens) {
}
