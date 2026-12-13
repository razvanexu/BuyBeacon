package com.buybeacon.backend.controller;

import com.buybeacon.backend.dto.ProductLimitDto;
import com.buybeacon.backend.service.ProductLimitService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.security.Principal;

@RestController
@RequestMapping("/api/limits")
@Tag(name = "Limits", description = "Product limits by account type")
public class ProductLimitController {

    private final ProductLimitService productLimitService;

    public ProductLimitController(ProductLimitService productLimitService) {
        this.productLimitService = productLimitService;
    }

    @GetMapping
    @Operation(summary = "Get the caller's product limit",
            description = "Returns the guest limit without a token and the account limit with one.")
    public ProductLimitDto getLimit(Principal principal) {
        return new ProductLimitDto(productLimitService.maxProducts(principal != null));
    }
}
