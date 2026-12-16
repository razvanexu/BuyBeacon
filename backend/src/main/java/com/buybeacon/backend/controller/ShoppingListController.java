package com.buybeacon.backend.controller;

import com.buybeacon.backend.dto.AddListItemRequestDto;
import com.buybeacon.backend.dto.SetTargetChainRequestDto;
import com.buybeacon.backend.dto.SetTargetShopRequestDto;
import com.buybeacon.backend.dto.ShoppingListItemDto;
import com.buybeacon.backend.dto.UpdateListItemRequestDto;
import com.buybeacon.backend.service.ShoppingListService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.security.Principal;
import java.util.List;

@RestController
@RequestMapping("/api/me/list")
@Tag(name = "Shopping list", description = "The list saved in the logged-in account")
public class ShoppingListController {

    private final ShoppingListService shoppingListService;

    public ShoppingListController(ShoppingListService shoppingListService) {
        this.shoppingListService = shoppingListService;
    }

    @GetMapping
    @Operation(summary = "Get the list", description = "Products in the order they were added.")
    public List<ShoppingListItemDto> getItems(Principal principal) {
        return shoppingListService.getItems(userId(principal));
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Add a product")
    @ApiResponse(responseCode = "201", description = "Product added")
    @ApiResponse(responseCode = "400", description = "Missing or too long name")
    @ApiResponse(responseCode = "403", description = "Product limit reached")
    @ApiResponse(responseCode = "409", description = "Product already in the list")
    public ShoppingListItemDto addItem(@RequestBody AddListItemRequestDto request, Principal principal) {
        return shoppingListService.addItem(userId(principal), request.name());
    }

    @PutMapping("/{id}")
    @Operation(summary = "Rename a product or mark it as bought")
    @ApiResponse(responseCode = "200", description = "Product updated")
    @ApiResponse(responseCode = "400", description = "Nothing to change or invalid name")
    @ApiResponse(responseCode = "404", description = "Product not in the caller's list")
    @ApiResponse(responseCode = "409", description = "Another product already has this name")
    public ShoppingListItemDto updateItem(@PathVariable long id,
                                          @RequestBody UpdateListItemRequestDto request,
                                          Principal principal) {
        return shoppingListService.updateItem(userId(principal), id, request.name(), request.resolved());
    }

    @PutMapping("/{id}/target-shop")
    @Operation(summary = "Choose the only shop for a product",
            description = "OpenStreetMap shops come from the saved areas, Google Places shops are read by id.")
    @ApiResponse(responseCode = "200", description = "Shop chosen")
    @ApiResponse(responseCode = "400", description = "Missing shop id")
    @ApiResponse(responseCode = "404", description = "Product not in the caller's list or unknown shop")
    @ApiResponse(responseCode = "503", description = "Google Places is not available or its daily cap is reached")
    public ShoppingListItemDto setTargetShop(@PathVariable long id,
                                             @RequestBody SetTargetShopRequestDto request,
                                             Principal principal) {
        return shoppingListService.setTargetShop(userId(principal), id, request.shopId());
    }

    @DeleteMapping("/{id}/target-shop")
    @Operation(summary = "Accept any shop for a product again")
    @ApiResponse(responseCode = "200", description = "No shop chosen any more")
    @ApiResponse(responseCode = "404", description = "Product not in the caller's list")
    public ShoppingListItemDto clearTargetShop(@PathVariable long id, Principal principal) {
        return shoppingListService.clearTargetShop(userId(principal), id);
    }

    @PutMapping("/{id}/target-chain")
    @Operation(summary = "Choose a store chain for a product",
            description = "Any shop of the chain will do. Replaces the chosen shop, if there was one.")
    @ApiResponse(responseCode = "200", description = "Chain chosen")
    @ApiResponse(responseCode = "400", description = "Missing chain id")
    @ApiResponse(responseCode = "404", description = "Product not in the caller's list or unknown chain")
    public ShoppingListItemDto setTargetChain(@PathVariable long id,
                                              @RequestBody SetTargetChainRequestDto request,
                                              Principal principal) {
        return shoppingListService.setTargetChain(userId(principal), id, request.chainId());
    }

    @DeleteMapping("/{id}/target-chain")
    @Operation(summary = "Remove the store chain of a product")
    @ApiResponse(responseCode = "200", description = "No chain chosen any more")
    @ApiResponse(responseCode = "404", description = "Product not in the caller's list")
    public ShoppingListItemDto clearTargetChain(@PathVariable long id, Principal principal) {
        return shoppingListService.clearTargetChain(userId(principal), id);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Delete a product")
    @ApiResponse(responseCode = "204", description = "Product deleted")
    @ApiResponse(responseCode = "404", description = "Product not in the caller's list")
    public void deleteItem(@PathVariable long id, Principal principal) {
        shoppingListService.deleteItem(userId(principal), id);
    }

    private long userId(Principal principal) {
        return Long.parseLong(principal.getName());
    }
}
