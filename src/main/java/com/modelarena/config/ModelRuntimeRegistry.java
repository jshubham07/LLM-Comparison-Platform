package com.modelarena.config;

import java.time.Duration;
import java.util.List;
import java.util.Optional;

import com.modelarena.model.ModelDefinition;

public class ModelRuntimeRegistry {
    private final List<ModelDefinition> models;
    private final Duration requestTimeout;

    public ModelRuntimeRegistry(List<ModelDefinition> models, Duration requestTimeout) {
        this.models = List.copyOf(models);
        this.requestTimeout = requestTimeout;
    }

    public List<ModelDefinition> models() { return models; }
    public Duration requestTimeout() { return requestTimeout; }
    public Optional<ModelDefinition> find(String modelId) {
        return models.stream().filter(model -> model.id().equals(modelId)).findFirst();
    }
}
