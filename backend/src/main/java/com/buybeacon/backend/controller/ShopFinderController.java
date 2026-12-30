package com.buybeacon.backend.controller;

import com.buybeacon.backend.dto.ProductSearchRequestDto;
import com.buybeacon.backend.dto.ShopResponseDto;
import com.buybeacon.backend.dto.StockRequestDto;
import com.buybeacon.backend.exception.ApiException;
import com.buybeacon.backend.exception.ErrorCode;
import com.buybeacon.backend.service.ProductLimitService;
import com.buybeacon.backend.service.ShopFinderService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.security.Principal;
import java.util.List;

/**
 * Main REST controller for the application.
 * Defines public API endpoints for the mobile app.
 */
@RestController
@RequestMapping("/api")
@Tag(name = "Shop Finder", description = "Resolves product names to nearby shop locations")
public class ShopFinderController {
    private static final Logger logger = LoggerFactory.getLogger(ShopFinderController.class);

    private final ShopFinderService shopFinderService;
    private final ProductLimitService productLimitService;

    public ShopFinderController(ShopFinderService shopFinderService, ProductLimitService productLimitService) {
        this.shopFinderService = shopFinderService;
        this.productLimitService = productLimitService;
    }

    /**
     * Endpoint for finding shops based on a list of products.
     *
     * @param requestDto - DTO containing the list of products from front-end
     * @return A response entity containing the list of found shop locations.
     * @PostMapping("/shops/find") maps this method to handle HTTP POST requests to /api/"/shops/find".
     * @RequestBody tells Spring to deserialize the incoming JSON request body
     * into ProductSearchRequestDto object.
     */
    @PostMapping("/shops/find")
    @Operation(summary = "Find shops carrying the given products",
            description = "For each product, resolves its crowdsourced category and searches nearby via Google Places. Returns deduplicated shops, each with the subset of requested products it's expected to carry. Shops of the requested chains come only from OpenStreetMap.")
    @ApiResponse(responseCode = "200", description = "Shops found (possibly empty list)")
    @ApiResponse(responseCode = "400", description = "No products and no chains")
    @ApiResponse(responseCode = "401", description = "Chains requested without logging in")
    @ApiResponse(responseCode = "403", description = "More products than the caller's limit")
    public ResponseEntity<List<ShopResponseDto>> findShops(@RequestBody ProductSearchRequestDto requestDto,
                                                           Principal principal) {
        List<String> products = distinctValues(requestDto.products());
        List<String> chains = distinctValues(requestDto.chains());
        if (products.isEmpty() && chains.isEmpty()) {
            logger.warn("Received an empty or invalid product search request");
            return ResponseEntity.badRequest().build();
        }

        if (!chains.isEmpty() && principal == null) {
            throw new ApiException(ErrorCode.LOGIN_REQUIRED);
        }
        productLimitService.checkLimit(products.size() + chains.size(), principal != null);

        logger.info("Handling POST request on api/shops/find");
        List<ShopResponseDto> shopLocations = shopFinderService.findShops(
                products, chains, requestDto.latitude(), requestDto.longitude());
        return ResponseEntity.ok(shopLocations);
    }

    @PostMapping("/shops/stock")
    @Operation(summary = "Read the stock uploaded by the shops",
            description = "Looks only in the product lists uploaded by companies, so it is cheap to repeat. Covers the stores near the user and at most 10 of the chosen shops, at any distance. A chosen shop with a list is returned even if it sells none of the products; nothing is known about the stock of a shop missing from the answer.")
    @ApiResponse(responseCode = "200", description = "Shops with an uploaded list (possibly none)")
    @ApiResponse(responseCode = "400", description = "No products or more chosen shops than products")
    @ApiResponse(responseCode = "403", description = "More products than the caller's limit")
    public List<ShopResponseDto> findStock(@RequestBody StockRequestDto request, Principal principal) {
        List<String> products = distinctValues(request.products());
        List<String> shopIds = distinctValues(request.shopIds());
        if (products.isEmpty() || shopIds.size() > products.size()) {
            throw new ApiException(ErrorCode.MALFORMED_REQUEST);
        }
        productLimitService.checkLimit(products.size(), principal != null);
        return shopFinderService.findStock(products, shopIds, request.latitude(), request.longitude());
    }

    private List<String> distinctValues(List<String> values) {
        if (values == null) {
            return List.of();
        }
        return values.stream()
                .filter(value -> value != null && !value.isBlank())
                .distinct()
                .toList();
    }
}
