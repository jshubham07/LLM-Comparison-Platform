package com.modelarena.controller;

import com.modelarena.dto.ComparisonEvent;
import com.modelarena.dto.ComparisonRequest;
import com.modelarena.service.ComparisonService;
import jakarta.validation.Valid;
import org.springframework.http.MediaType;
import org.springframework.http.codec.ServerSentEvent;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import reactor.core.publisher.Flux;

@RestController
@RequestMapping("/api/v1/comparisons")
public class ComparisonController {
    private final ComparisonService comparisonService;

    public ComparisonController(ComparisonService comparisonService) {
        this.comparisonService = comparisonService;
    }

    @PostMapping(path = "/stream", consumes = MediaType.APPLICATION_JSON_VALUE,
            produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public Flux<ServerSentEvent<ComparisonEvent>> stream(@Valid @RequestBody ComparisonRequest request) {
        return comparisonService.streamComparison(request.prompt())
                .map(event -> ServerSentEvent.builder(event)
                        .event(event.eventType().name())
                        .build());
    }
}
