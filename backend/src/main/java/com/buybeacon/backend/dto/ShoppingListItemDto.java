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
        Instant createdAt,
        @Schema(description = "The only shop the user wants for this product, null if any shop will do")
        TargetShopDto targetShop,
        @Schema(description = "The store chain the user wants for this product, null if none was chosen")
        StoreChainDto targetChain) {

    public static ShoppingListItemDto from(ShoppingListItem item) {
        return new ShoppingListItemDto(item.getId(), item.getName(), item.isResolved(), item.getCreatedAt(),
                TargetShopDto.from(item.getTargetShop()), StoreChainDto.from(item.getTargetChain()));
    }
}
