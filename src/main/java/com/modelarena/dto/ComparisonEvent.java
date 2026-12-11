package com.modelarena.dto;

import java.time.Instant;

import com.modelarena.model.ComparisonEventType;
import com.modelarena.model.ExecutionStatus;

public record ComparisonEvent(
        String runId,
        String modelId,
        ComparisonEventType eventType,
        Instant timestamp,
        Long elapsedMs,
        String chunk,
        Integer firstTextOrder,
        Integer completionOrder,
        ExecutionStatus status,
        String error,
        Integer promptTokens,
        Integer completionTokens,
        Integer totalTokens,
        ComparisonSummary summary) {
}
