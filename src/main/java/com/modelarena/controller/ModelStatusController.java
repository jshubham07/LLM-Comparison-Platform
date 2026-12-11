package com.modelarena.controller;

import java.util.List;

import com.modelarena.dto.ModelStatusResponse;
import com.modelarena.service.ModelStatusService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1")
public class ModelStatusController {
    private final ModelStatusService modelStatusService;

    public ModelStatusController(ModelStatusService modelStatusService) {
        this.modelStatusService = modelStatusService;
    }

    @GetMapping("/models")
    public List<ModelStatusResponse> models() {
        return modelStatusService.getModels();
    }

    @GetMapping("/health")
    public HealthResponse health() {
        return new HealthResponse("UP", "MODEL ARENA is ready", "Provider health is checked per comparison");
    }

    public record HealthResponse(String status, String application, String providerHealth) { }
}
