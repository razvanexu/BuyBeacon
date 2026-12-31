package com.buybeacon.backend.controller;

import com.buybeacon.backend.dto.AuthResponseDto;
import com.buybeacon.backend.dto.CompanyProfileDto;
import com.buybeacon.backend.dto.CredentialsRequestDto;
import com.buybeacon.backend.dto.PasswordLinkRequestDto;
import com.buybeacon.backend.dto.SetPasswordRequestDto;
import com.buybeacon.backend.service.CompanyAccountService;
import com.buybeacon.backend.service.CompanyAuthService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.security.Principal;

@RestController
@RequestMapping("/api/company")
@Tag(name = "Company account", description = "Login for companies, separate from app accounts")
public class CompanyController {

    private final CompanyAuthService companyAuthService;
    private final CompanyAccountService companyAccountService;
    private final ClientIpResolver clientIpResolver;

    public CompanyController(CompanyAuthService companyAuthService, CompanyAccountService companyAccountService,
                             ClientIpResolver clientIpResolver) {
        this.companyAuthService = companyAuthService;
        this.companyAccountService = companyAccountService;
        this.clientIpResolver = clientIpResolver;
    }

    @PostMapping("/auth/login")
    @Operation(summary = "Log in as a company", description = "The token works only under /api/company.")
    @ApiResponse(responseCode = "200", description = "Logged in")
    @ApiResponse(responseCode = "400", description = "Missing email or password")
    @ApiResponse(responseCode = "401", description = "Invalid email or password")
    @ApiResponse(responseCode = "403", description = "Account or company disabled")
    @ApiResponse(responseCode = "429", description = "Too many failed attempts")
    public AuthResponseDto login(@RequestBody CredentialsRequestDto request, HttpServletRequest httpRequest) {
        return companyAuthService.login(request.email(), request.password(), clientIpResolver.resolve(httpRequest));
    }

    @PostMapping("/auth/password-link")
    @ResponseStatus(HttpStatus.ACCEPTED)
    @Operation(summary = "Email a link to choose a new password",
            description = "The answer is the same for an unknown email. The link is valid for one hour, or 3 days if "
                    + "the account has no password yet.")
    @ApiResponse(responseCode = "202", description = "The email is sent if there is such an account")
    @ApiResponse(responseCode = "400", description = "Invalid email")
    @ApiResponse(responseCode = "403", description = "Account emails are disabled")
    public void requestLink(@RequestBody PasswordLinkRequestDto request, HttpServletRequest httpRequest) {
        companyAccountService.requestLink(request.email(), clientIpResolver.resolve(httpRequest));
    }

    @PostMapping("/auth/password")
    @Operation(summary = "Choose a password with the emailed link",
            description = "The link works once. Every token issued before is invalidated.")
    @ApiResponse(responseCode = "200", description = "Password saved, logged in")
    @ApiResponse(responseCode = "400", description = "The link is wrong, used or expired, or the password is not accepted")
    public AuthResponseDto setPassword(@RequestBody SetPasswordRequestDto request) {
        return companyAccountService.setPassword(request.token(), request.password());
    }

    @GetMapping("/me")
    @Operation(summary = "Show the logged-in account and its company")
    @ApiResponse(responseCode = "200", description = "The account")
    @ApiResponse(responseCode = "401", description = "Not logged in as a company")
    public CompanyProfileDto getProfile(Principal principal) {
        return companyAuthService.getProfile(Long.parseLong(principal.getName()));
    }
}
