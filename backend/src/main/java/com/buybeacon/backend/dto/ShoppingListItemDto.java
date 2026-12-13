package com.buybeacon.backend.dto;

import com.buybeacon.backend.entity.ShoppingListItem;
import io.swagger.v3.oas.annotations.media.Schema;

import java.time.Instant;

public record ShoppingListItemDto(
        Long id,
        @Schema(description = "Product name as written by the user", example = "Pâine")
        String name,
        @Schema(description = "Whether the product was bought")
        boolean resolved,
        Instant createdAt) {

    public static ShoppingListItemDto from(ShoppingListItem item) {
        return new ShoppingListItemDto(item.getId(), item.getName(), item.isResolved(), item.getCreatedAt());
    }
}
