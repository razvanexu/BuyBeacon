package com.buybeacon.backend.controller;

import com.buybeacon.backend.dto.StoreChainDto;
import com.buybeacon.backend.service.StoreChainService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/chains")
@Tag(name = "Store chains", description = "Chains a product can be assigned to")
public class StoreChainController {

    private final StoreChainService storeChainService;

    public StoreChainController(StoreChainService storeChainService) {
        this.storeChainService = storeChainService;
    }

    @GetMapping
    @Operation(summary = "List the store chains", description = "In alphabetical order.")
    @ApiResponse(responseCode = "200", description = "All chains")
    @ApiResponse(responseCode = "401", description = "Not logged in")
    public List<StoreChainDto> getChains() {
        return storeChainService.getChains();
    }
}
