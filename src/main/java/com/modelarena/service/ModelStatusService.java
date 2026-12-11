package com.modelarena.service;

import java.util.List;

import com.modelarena.config.ModelRuntimeRegistry;
import com.modelarena.dto.ModelStatusResponse;
import org.springframework.stereotype.Service;

@Service
public class ModelStatusService {
    private final ModelRuntimeRegistry registry;

    public ModelStatusService(ModelRuntimeRegistry registry) {
        this.registry = registry;
    }

    public List<ModelStatusResponse> getModels() {
        return registry.models().stream()
                .map(model -> new ModelStatusResponse(model.id(), model.name(), model.provider(),
                        model.modelIdentifier(), model.availability(), model.availabilityMessage()))
                .toList();
    }
}
