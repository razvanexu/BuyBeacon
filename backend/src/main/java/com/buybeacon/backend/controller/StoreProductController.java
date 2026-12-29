package com.buybeacon.backend.controller;

import com.buybeacon.backend.dto.ProductImportResultDto;
import com.buybeacon.backend.dto.StoreProductDto;
import com.buybeacon.backend.model.CompanySession;
import com.buybeacon.backend.service.StoreProductService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.io.InputStream;
import java.util.List;

@RestController
@RequestMapping("/api/company/stores/{storeId}/products")
@Tag(name = "Store products", description = "The products sold by a store of the logged-in company")
public class StoreProductController {

    private final StoreProductService storeProductService;

    public StoreProductController(StoreProductService storeProductService) {
        this.storeProductService = storeProductService;
    }

    @GetMapping
    @Operation(summary = "List the products of a store", description = "In the order of the uploaded file.")
    @ApiResponse(responseCode = "200", description = "All products of the store")
    @ApiResponse(responseCode = "404", description = "The company has no such store")
    public List<StoreProductDto> getProducts(@PathVariable long storeId, JwtAuthenticationToken authentication) {
        return storeProductService.getProducts(CompanySessions.from(authentication), storeId);
    }

    @PutMapping
    @Operation(summary = "Replace the products of a store",
            description = "A CSV UTF-8 file with the columns nume, categorie and stoc, separated by ; or by a comma. "
                    + "Only nume is required. The category is an id or an exact name; without it, one is chosen from "
                    + "the product name. At most 2,000 products. If a row is not valid, nothing is saved. A file with "
                    + "only the column names removes all products. Needs the locationVersion of the store the "
                    + "caller has seen.")
    @ApiResponse(responseCode = "200", description = "Products saved")
    @ApiResponse(responseCode = "400", description = "The file or some of its rows are not valid")
    @ApiResponse(responseCode = "404", description = "The company has no such store")
    @ApiResponse(responseCode = "409", description = "The store moved, or a newer file was uploaded meanwhile")
    public ProductImportResultDto replaceProducts(@PathVariable long storeId,
                                                  @RequestParam(required = false) Integer locationVersion,
                                                  InputStream file,
                                                  JwtAuthenticationToken authentication) {
        return storeProductService.replaceProducts(CompanySessions.from(authentication), storeId, locationVersion, file);
    }
}
