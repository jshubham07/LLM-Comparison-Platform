package com.modelarena.dto;

import java.util.List;

import com.modelarena.model.ModelResult;

public record ComparisonSummary(
        String runId,
        String fastestFirstResponseModelId,
        String fastestCompletionModelId,
        String slowestCompletionModelId,
        List<String> firstTextRanking,
        List<String> completionRanking,
        List<ModelResult> results) {
}
