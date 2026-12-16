package com.buybeacon.backend.controller;

import com.buybeacon.backend.dto.AppSettingsDto;
import com.buybeacon.backend.service.AppSettingsService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.security.Principal;

@RestController
@RequestMapping("/api/admin/settings")
@Tag(name = "Settings administration", description = "Limits and shop search settings, for admins only")
public class SettingsAdminController {

    private final AppSettingsService appSettingsService;

    public SettingsAdminController(AppSettingsService appSettingsService) {
        this.appSettingsService = appSettingsService;
    }

    @GetMapping
    @Operation(summary = "Show the current settings")
    @ApiResponse(responseCode = "200", description = "All settings")
    @ApiResponse(responseCode = "401", description = "Not logged in")
    @ApiResponse(responseCode = "403", description = "Not an admin")
    public AppSettingsDto getSettings() {
        return appSettingsService.getSettings();
    }

    @PatchMapping
    @Operation(summary = "Change some of the settings",
            description = "Applies from the next search. If one value is not allowed, nothing is changed.")
    @ApiResponse(responseCode = "200", description = "All settings, after the change")
    @ApiResponse(responseCode = "400", description = "Nothing to change or a value is not allowed")
    @ApiResponse(responseCode = "401", description = "Not logged in")
    @ApiResponse(responseCode = "403", description = "Not an admin")
    public AppSettingsDto updateSettings(@RequestBody AppSettingsDto changes, Principal principal) {
        return appSettingsService.updateSettings(Long.parseLong(principal.getName()), changes);
    }
}
