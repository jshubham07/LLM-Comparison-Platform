package com.modelarena.config;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class AiModelConfigTest {

    @Test
    void missingCredentialsKeepTheApplicationUsableAndGroqDisabledByDefault() {
        ModelArenaProperties properties = new ModelArenaProperties();
        ModelRuntimeRegistry registry = new AiModelConfig().modelRuntimeRegistry(properties);

        assertThat(registry.models()).hasSize(4);
        assertThat(registry.find("gemini").orElseThrow().availability().name()).isEqualTo("NOT_CONFIGURED");
        assertThat(registry.find("gpt-oss").orElseThrow().availability().name()).isEqualTo("DISABLED");
        assertThat(registry.find("qwen").orElseThrow().availability().name()).isEqualTo("DISABLED");
        assertThat(registry.find("deepseek").orElseThrow().availability().name()).isEqualTo("CONFIGURED");
        assertThat(registry.find("gpt-oss").orElseThrow().chatModel()).isNull();
    }

    @Test
    void enabledGroqWithoutKeyIsNotConfiguredAndDoesNotCreateClients() {
        ModelArenaProperties properties = new ModelArenaProperties();
        properties.getGroq().setEnabled(true);

        ModelRuntimeRegistry registry = new AiModelConfig().modelRuntimeRegistry(properties);

        assertThat(registry.find("gpt-oss").orElseThrow().availability().name()).isEqualTo("NOT_CONFIGURED");
        assertThat(registry.find("qwen").orElseThrow().availability().name()).isEqualTo("NOT_CONFIGURED");
        assertThat(registry.find("qwen").orElseThrow().chatModel()).isNull();
    }
}
