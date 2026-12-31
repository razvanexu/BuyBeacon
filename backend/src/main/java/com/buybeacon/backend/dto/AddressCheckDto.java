package com.buybeacon.backend.dto;

import com.buybeacon.backend.model.AddressDifference;
import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "How a written address differs from the place chosen on the map")
public record AddressCheckDto(
        @Schema(description = "The first difference found. NONE also when the map does not know enough.")
        AddressDifference difference,
        @Schema(description = "The number, street or locality on the map", example = "12", nullable = true)
        String onMap,
        @Schema(description = "The written address with the number from the map, only for another number",
                example = "Strada Lungă 12, Arad", nullable = true)
        String corrected) {

    public static final AddressCheckDto SAME = new AddressCheckDto(AddressDifference.NONE, null, null);
}
