package com.buybeacon.backend.controller;

import com.buybeacon.backend.dto.ProductCategoryDisputeDto;
import com.buybeacon.backend.dto.SaveCategoryRequestDto;
import com.buybeacon.backend.service.ProductCategoryService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/admin/product-categories")
@Tag(name = "Admin product categories", description = "Settles products for which people chose different categories")
public class ProductCategoryAdminController {
    private final ProductCategoryService categories;

    public ProductCategoryAdminController(ProductCategoryService categories) {
        this.categories = categories;
    }

    @GetMapping("/disputes")
    @Operation(summary = "List the disputed products and the ones settled by an admin",
            description = "Unsettled products first, then by the number of votes. At most 100 at a time.")
    public List<ProductCategoryDisputeDto> findDisputes(
            @RequestParam(defaultValue = "0") int offset, @RequestParam(defaultValue = "50") int limit) {
        return categories.findDisputes(offset, limit);
    }

    @GetMapping("/votes")
    public List<ProductCategoryDisputeDto.Vote> findVotes(@RequestParam String product) {
        return categories.findVotes(product);
    }

    @PutMapping("/override")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void fixCategory(@RequestBody SaveCategoryRequestDto request) {
        categories.fixCategory(request.product(), request.categoryId());
    }

    @DeleteMapping("/override")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void removeOverride(@RequestParam String product) {
        categories.removeOverride(product);
    }

    @DeleteMapping("/votes")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteVote(@RequestParam String product, @RequestParam long userId) {
        categories.deleteVote(product, userId);
    }
}
