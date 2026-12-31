package com.buybeacon.backend.controller;

import com.buybeacon.backend.dto.CompanyStoreDto;
import com.buybeacon.backend.dto.StoreStatusRequestDto;
import com.buybeacon.backend.model.StoreStatus;
import com.buybeacon.backend.service.StoreAdminService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.security.Principal;
import java.util.List;

@RestController
@RequestMapping("/api/admin/stores")
@Tag(name = "Store administration", description = "The stores of all companies, for admins only")
public class StoreAdminController {

    private final StoreAdminService storeAdminService;

    public StoreAdminController(StoreAdminService storeAdminService) {
        this.storeAdminService = storeAdminService;
    }

    @GetMapping
    @Operation(summary = "List the stores of all companies", description = "All of them, or only those with a status.")
    @ApiResponse(responseCode = "200", description = "The stores, in the order they were added")
    @ApiResponse(responseCode = "400", description = "Unknown status")
    public List<CompanyStoreDto> getStores(@RequestParam(required = false) StoreStatus status) {
        return storeAdminService.getStores(status);
    }

    @PatchMapping("/{id}/status")
    @Operation(summary = "Disable or activate a store",
            description = "A disabled store is not shown in the app, even if its company changes it.")
    @ApiResponse(responseCode = "200", description = "Status changed")
    @ApiResponse(responseCode = "400", description = "Unknown status, missing reason or version")
    @ApiResponse(responseCode = "404", description = "No such store")
    @ApiResponse(responseCode = "409", description = "The store changed meanwhile, or its map shop belongs to another company")
    public CompanyStoreDto changeStatus(@PathVariable long id,
                                        @RequestBody StoreStatusRequestDto request,
                                        Principal principal) {
        return storeAdminService.changeStatus(
                Long.parseLong(principal.getName()), id, request.status(), request.reason(), request.version());
    }
}
