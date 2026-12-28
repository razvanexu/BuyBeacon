package com.buybeacon.backend.controller;

import com.buybeacon.backend.dto.SaveStoreRequestDto;
import com.buybeacon.backend.dto.StoreDto;
import com.buybeacon.backend.model.CompanySession;
import com.buybeacon.backend.service.JwtTokenService;
import com.buybeacon.backend.service.StoreService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.HttpStatus;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/company/stores")
@Tag(name = "Company stores", description = "The stores of the logged-in company")
public class StoreController {

    private final StoreService storeService;

    public StoreController(StoreService storeService) {
        this.storeService = storeService;
    }

    @GetMapping
    @Operation(summary = "List the company's stores", description = "In the order they were added.")
    @ApiResponse(responseCode = "200", description = "All stores of the company")
    public List<StoreDto> getStores(JwtAuthenticationToken authentication) {
        return storeService.getStores(session(authentication));
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Add a store", description = "It waits for an admin's approval.")
    @ApiResponse(responseCode = "201", description = "Store added")
    @ApiResponse(responseCode = "400", description = "Missing or invalid values")
    @ApiResponse(responseCode = "403", description = "Store limit reached")
    @ApiResponse(responseCode = "409", description = "The company already has this map shop")
    public StoreDto addStore(@RequestBody SaveStoreRequestDto request, JwtAuthenticationToken authentication) {
        return storeService.addStore(session(authentication), request);
    }

    @PutMapping("/{id}")
    @Operation(summary = "Replace the details of a store",
            description = "Any change sends the store back to an admin for approval.")
    @ApiResponse(responseCode = "200", description = "Store saved")
    @ApiResponse(responseCode = "400", description = "Missing or invalid values, or missing version")
    @ApiResponse(responseCode = "404", description = "The company has no such store")
    @ApiResponse(responseCode = "409", description = "The store changed meanwhile, or the company already has this map shop")
    public StoreDto updateStore(@PathVariable long id,
                                @RequestBody SaveStoreRequestDto request,
                                JwtAuthenticationToken authentication) {
        return storeService.updateStore(session(authentication), id, request);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Delete a store", description = "Needs the version of the store the caller has seen.")
    @ApiResponse(responseCode = "204", description = "Store deleted")
    @ApiResponse(responseCode = "400", description = "Missing version")
    @ApiResponse(responseCode = "409", description = "The store changed meanwhile")
    @ApiResponse(responseCode = "404", description = "The company has no such store")
    public void deleteStore(@PathVariable long id,
                            @RequestParam(required = false) Integer version,
                            JwtAuthenticationToken authentication) {
        storeService.deleteStore(session(authentication), id, version);
    }

    private CompanySession session(JwtAuthenticationToken authentication) {
        Number tokenVersion = authentication.getToken().getClaim(JwtTokenService.TOKEN_VERSION_CLAIM);
        return new CompanySession(Long.parseLong(authentication.getName()), tokenVersion.intValue());
    }
}
