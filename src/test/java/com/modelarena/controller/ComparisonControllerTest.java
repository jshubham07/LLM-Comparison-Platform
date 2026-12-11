package com.modelarena.controller;

import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;

import com.modelarena.dto.ComparisonEvent;
import com.modelarena.dto.ComparisonRequest;
import com.modelarena.exception.ApiExceptionHandler;
import com.modelarena.model.ComparisonEventType;
import com.modelarena.service.ComparisonService;
import java.time.Instant;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webflux.test.autoconfigure.WebFluxTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.reactive.server.WebTestClient;
import reactor.core.publisher.Flux;

@WebFluxTest(controllers = ComparisonController.class)
@Import(ApiExceptionHandler.class)
class ComparisonControllerTest {
    @Autowired
    private WebTestClient client;

    @MockitoBean
    private ComparisonService comparisonService;

    @Test
    void acceptsAValidPromptAndReturnsStructuredServerSentEvents() {
        ComparisonEvent event = new ComparisonEvent("run-123", null, ComparisonEventType.RUN_STARTED,
                Instant.parse("2026-01-01T00:00:00Z"), 0L, null, null, null,
                null, null, null, null, null, null);
        when(comparisonService.streamComparison(anyString())).thenReturn(Flux.just(event));

        client.post().uri("/api/v1/comparisons/stream")
                .contentType(MediaType.APPLICATION_JSON)
                .accept(MediaType.TEXT_EVENT_STREAM)
                .bodyValue(new ComparisonRequest("Explain reactive streams"))
                .exchange()
                .expectStatus().isOk()
                .expectHeader().contentTypeCompatibleWith(MediaType.TEXT_EVENT_STREAM)
                .expectBody(String.class)
                .value(body -> org.assertj.core.api.Assertions.assertThat(body)
                        .contains("event:RUN_STARTED")
                        .contains("\"runId\":\"run-123\"")
                        .contains("\"eventType\":\"RUN_STARTED\""));
    }

    @Test
    void rejectsAnEmptyPromptWithAClientError() {
        client.post().uri("/api/v1/comparisons/stream")
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue(new ComparisonRequest("   "))
                .exchange()
                .expectStatus().isBadRequest()
                .expectBody(String.class)
                .value(body -> org.assertj.core.api.Assertions.assertThat(body)
                        .contains("\"status\":400")
                        .contains("Bad Request"));
    }
}
