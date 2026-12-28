package com.buybeacon.backend.controller;

import com.buybeacon.backend.dto.AuthResponseDto;
import com.buybeacon.backend.dto.CompanyDto;
import com.buybeacon.backend.dto.CredentialsRequestDto;
import com.buybeacon.backend.service.CompanyAuthService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.security.Principal;

@RestController
@RequestMapping("/api/company")
@Tag(name = "Company account", description = "Login for companies, separate from app accounts")
public class CompanyController {

    private final CompanyAuthService companyAuthService;
    private final ClientIpResolver clientIpResolver;

    public CompanyController(CompanyAuthService companyAuthService, ClientIpResolver clientIpResolver) {
        this.companyAuthService = companyAuthService;
        this.clientIpResolver = clientIpResolver;
    }

    @PostMapping("/auth/login")
    @Operation(summary = "Log in as a company", description = "The token works only under /api/company.")
    @ApiResponse(responseCode = "200", description = "Logged in")
    @ApiResponse(responseCode = "400", description = "Missing email or password")
    @ApiResponse(responseCode = "401", description = "Invalid email or password")
    @ApiResponse(responseCode = "403", description = "Company disabled")
    @ApiResponse(responseCode = "429", description = "Too many failed attempts")
    public AuthResponseDto login(@RequestBody CredentialsRequestDto request, HttpServletRequest httpRequest) {
        return companyAuthService.login(request.email(), request.password(), clientIpResolver.resolve(httpRequest));
    }

    @GetMapping("/me")
    @Operation(summary = "Show the logged-in company")
    @ApiResponse(responseCode = "200", description = "The company")
    @ApiResponse(responseCode = "401", description = "Not logged in as a company")
    public CompanyDto getCompany(Principal principal) {
        return companyAuthService.getCompany(Long.parseLong(principal.getName()));
    }
}
