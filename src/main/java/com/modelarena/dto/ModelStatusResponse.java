package com.modelarena.dto;

import com.modelarena.model.ModelAvailability;

public record ModelStatusResponse(
        String id,
        String name,
        String provider,
        String modelIdentifier,
        ModelAvailability availability,
        String availabilityMessage) {
}
