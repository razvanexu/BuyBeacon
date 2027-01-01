package com.buybeacon.backend.controller;

import com.buybeacon.backend.dto.StoreApiKeyDto;
import com.buybeacon.backend.service.StoreApiKeyService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.HttpStatus;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/company/stores/{storeId}/api-key")
@Tag(name = "Store API key", description = "The key with which a program uploads the products of a store")
public class StoreApiKeyController {

    private final StoreApiKeyService apiKeyService;

    public StoreApiKeyController(StoreApiKeyService apiKeyService) {
        this.apiKeyService = apiKeyService;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Create the key of a store",
            description = "The key is returned only now. A store that has a key gets a new one only with "
                    + "replace=true, and the old one stops working.")
    @ApiResponse(responseCode = "201", description = "Key created")
    @ApiResponse(responseCode = "403", description = "Only the company admin can do this")
    @ApiResponse(responseCode = "404", description = "The company has no such store")
    @ApiResponse(responseCode = "409", description = "The store already has a key")
    public StoreApiKeyDto createKey(@PathVariable long storeId,
                                    @RequestParam(defaultValue = "false") boolean replace,
                                    JwtAuthenticationToken authentication) {
        return apiKeyService.createKey(CompanySessions.from(authentication), storeId, replace);
    }

    @DeleteMapping
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Stop the key of a store", description = "The products already uploaded stay.")
    @ApiResponse(responseCode = "204", description = "The store has no key any more")
    @ApiResponse(responseCode = "403", description = "Only the company admin can do this")
    @ApiResponse(responseCode = "404", description = "The company has no such store")
    public void deleteKey(@PathVariable long storeId, JwtAuthenticationToken authentication) {
        apiKeyService.deleteKey(CompanySessions.from(authentication), storeId);
    }
}
