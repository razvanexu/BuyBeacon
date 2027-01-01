package com.buybeacon.backend.controller;

import com.buybeacon.backend.dto.ProductImportResultDto;
import com.buybeacon.backend.service.StoreProductService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.io.InputStream;

@RestController
@RequestMapping("/api/store/products")
@Tag(name = "Store upload", description = "For the programs of a store, with the API key of the store")
public class StoreUploadController {

    private final StoreProductService storeProductService;
    private final ClientIpResolver clientIpResolver;

    public StoreUploadController(StoreProductService storeProductService, ClientIpResolver clientIpResolver) {
        this.storeProductService = storeProductService;
        this.clientIpResolver = clientIpResolver;
    }

    @PutMapping
    @Operation(summary = "Replace the products of the store that has the key",
            description = "The same CSV UTF-8 file as in the portal, with the content type text/csv and the key in "
                    + "the X-Api-Key header. If a row is not valid, nothing is saved. A file without products is "
                    + "refused, so a failed export does not empty the store.")
    @ApiResponse(responseCode = "200", description = "Products saved")
    @ApiResponse(responseCode = "400", description = "The file or some of its rows are not valid")
    @ApiResponse(responseCode = "401", description = "The key is missing, wrong or stopped")
    @ApiResponse(responseCode = "403", description = "The company is disabled")
    @ApiResponse(responseCode = "409", description = "The store is disabled, or a newer list was saved meanwhile")
    @ApiResponse(responseCode = "429", description = "Too many wrong keys from this address")
    public ProductImportResultDto replaceProducts(@RequestHeader(name = "X-Api-Key", required = false) String apiKey,
                                                  InputStream file, HttpServletRequest request) {
        return storeProductService.replaceProducts(apiKey, clientIpResolver.resolve(request), file);
    }
}
