package com.buybeacon.backend.dto;

import com.buybeacon.backend.entity.StoreChain;
import io.swagger.v3.oas.annotations.media.Schema;

public record StoreChainDto(
        @Schema(example = "lidl") String id,
        @Schema(example = "Lidl") String name) {

    public static StoreChainDto from(StoreChain chain) {
        return chain == null ? null : new StoreChainDto(chain.getId(), chain.getName());
    }
}
