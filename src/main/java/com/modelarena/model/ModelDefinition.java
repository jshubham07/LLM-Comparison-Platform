package com.modelarena.model;

import org.springframework.ai.chat.model.ChatModel;

public record ModelDefinition(
        String id,
        String name,
        String provider,
        String modelIdentifier,
        ModelAvailability availability,
        String availabilityMessage,
        ChatModel chatModel) {
}
