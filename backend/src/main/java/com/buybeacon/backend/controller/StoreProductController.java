package com.buybeacon.backend.controller;

import com.buybeacon.backend.dto.ProductImportResultDto;
import com.buybeacon.backend.dto.StoreProductsDto;
import com.buybeacon.backend.model.ProductsVersion;
import com.buybeacon.backend.service.StoreProductService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.io.InputStream;
import java.time.Instant;

@RestController
@RequestMapping("/api/company/stores/{storeId}/products")
@Tag(name = "Store products", description = "The products sold by a store of the logged-in company")
public class StoreProductController {

    private final StoreProductService storeProductService;

    public StoreProductController(StoreProductService storeProductService) {
        this.storeProductService = storeProductService;
    }

    @GetMapping
    @Operation(summary = "List the products of a store", description = "In the order of the uploaded file, with the version to send back when they are changed.")
    @ApiResponse(responseCode = "200", description = "All products of the store")
    @ApiResponse(responseCode = "404", description = "The company has no such store")
    public StoreProductsDto getProducts(@PathVariable long storeId, JwtAuthenticationToken authentication) {
        return storeProductService.getProducts(CompanySessions.from(authentication), storeId);
    }

    @GetMapping(path = "/file", produces = "text/csv;charset=UTF-8")
    @Operation(summary = "Download the products of a store",
            description = "The same file as for uploading, with the stock saved now. Categories that were not chosen "
                    + "stay empty. Without products it has only the column names.")
    @ApiResponse(responseCode = "200", description = "A CSV UTF-8 file")
    @ApiResponse(responseCode = "404", description = "The company has no such store")
    public String getFile(@PathVariable long storeId, JwtAuthenticationToken authentication) {
        return storeProductService.getFile(CompanySessions.from(authentication), storeId);
    }

    @PutMapping
    @Operation(summary = "Replace the products of a store",
            description = "A CSV UTF-8 file with the columns nume, categorie and stoc, separated by ; or by a comma. "
                    + "Only nume is required. The category is an id or an exact name; without it, one is chosen from "
                    + "the product name. At most 2,000 products. If a row is not valid, nothing is saved. A file with "
                    + "only the column names removes all products, but only with removeAll=true. Needs the "
                    + "locationVersion and productsUploadedAt returned with the products the caller has seen.")
    @ApiResponse(responseCode = "200", description = "Products saved")
    @ApiResponse(responseCode = "400", description = "The file or some of its rows are not valid")
    @ApiResponse(responseCode = "404", description = "The company has no such store")
    @ApiResponse(responseCode = "409", description = "The store moved, or other products were saved meanwhile")
    public ProductImportResultDto replaceProducts(@PathVariable long storeId,
                                                  @RequestParam(required = false) Integer locationVersion,
                                                  @RequestParam(required = false) Instant productsUploadedAt,
                                                  @RequestParam(defaultValue = "false") boolean removeAll,
                                                  InputStream file,
                                                  JwtAuthenticationToken authentication) {
        return storeProductService.replaceProducts(CompanySessions.from(authentication), storeId,
                new ProductsVersion(locationVersion, productsUploadedAt), removeAll, file);
    }

    @PostMapping("/copy")
    @Operation(summary = "Copy the products of another store of the company",
            description = "Replaces the products of this store with the names and categories of the other one, "
                    + "without its stock. Needs the locationVersion and productsUploadedAt returned with the "
                    + "products of this store the caller has seen.")
    @ApiResponse(responseCode = "200", description = "Products saved")
    @ApiResponse(responseCode = "400", description = "Missing locationVersion or other store, or the same store")
    @ApiResponse(responseCode = "404", description = "The company has no such store")
    @ApiResponse(responseCode = "409",
            description = "The other store has no products, this store moved, or its products changed meanwhile")
    public ProductImportResultDto copyProducts(@PathVariable long storeId,
                                               @RequestParam(required = false) Integer locationVersion,
                                               @RequestParam(required = false) Instant productsUploadedAt,
                                               @RequestParam(name = "from", required = false) Long fromStoreId,
                                               JwtAuthenticationToken authentication) {
        return storeProductService.copyProducts(
                CompanySessions.from(authentication), storeId,
                new ProductsVersion(locationVersion, productsUploadedAt), fromStoreId);
    }
}
