package com.buybeacon.backend.controller;

import com.buybeacon.backend.dto.CategoryMappingDto;
import com.buybeacon.backend.dto.SaveCategoryMappingRequestDto;
import com.buybeacon.backend.service.CategoryMappingAdminService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.security.Principal;
import java.util.List;

@RestController
@RequestMapping("/api/admin/category-mappings")
@Tag(name = "Category mapping administration",
        description = "Which shops sell the products of a category, for admins only")
public class CategoryMappingAdminController {

    private final CategoryMappingAdminService categoryMappingAdminService;

    public CategoryMappingAdminController(CategoryMappingAdminService categoryMappingAdminService) {
        this.categoryMappingAdminService = categoryMappingAdminService;
    }

    @GetMapping
    @Operation(summary = "List the mappings",
            description = "A category without its own mapping uses the one of its nearest parent.")
    @ApiResponse(responseCode = "200", description = "All mappings")
    @ApiResponse(responseCode = "401", description = "Not logged in")
    @ApiResponse(responseCode = "403", description = "Not an admin")
    public List<CategoryMappingDto> getMappings() {
        return categoryMappingAdminService.getMappings();
    }

    @PutMapping("/{categoryId}")
    @Operation(summary = "Add or replace the mapping of a category", description = "Applies from the next search.")
    @ApiResponse(responseCode = "200", description = "Mapping saved")
    @ApiResponse(responseCode = "400", description = "Unknown category or invalid tags, types or keywords")
    @ApiResponse(responseCode = "401", description = "Not logged in")
    @ApiResponse(responseCode = "403", description = "Not an admin")
    public CategoryMappingDto saveMapping(@PathVariable String categoryId,
                                          @RequestBody SaveCategoryMappingRequestDto request,
                                          Principal principal) {
        return categoryMappingAdminService.saveMapping(Long.parseLong(principal.getName()), categoryId, request);
    }

    @DeleteMapping("/{categoryId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Delete the mapping of a category",
            description = "The category then uses the mapping of its nearest parent.")
    @ApiResponse(responseCode = "204", description = "Mapping deleted")
    @ApiResponse(responseCode = "401", description = "Not logged in")
    @ApiResponse(responseCode = "403", description = "Not an admin")
    @ApiResponse(responseCode = "404", description = "The category has no mapping")
    @ApiResponse(responseCode = "409", description = "The generic mapping cannot be deleted")
    public void deleteMapping(@PathVariable String categoryId, Principal principal) {
        categoryMappingAdminService.deleteMapping(Long.parseLong(principal.getName()), categoryId);
    }
}
