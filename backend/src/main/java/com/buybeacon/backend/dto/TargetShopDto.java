package com.buybeacon.backend.dto;

import com.buybeacon.backend.entity.TargetShop;
import io.swagger.v3.oas.annotations.media.Schema;

public record TargetShopDto(
        @Schema(example = "osm:node:123456") String shopId,
        @Schema(example = "Mega Image") String name,
        @Schema(example = "44.4561") double latitude,
        @Schema(example = "26.0731") double longitude) {

    public static TargetShopDto from(TargetShop shop) {
        return shop == null ? null
                : new TargetShopDto(shop.getShopId(), shop.getName(), shop.getLatitude(), shop.getLongitude());
    }
}
