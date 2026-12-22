package com.buybeacon.backend.controller;

import com.buybeacon.backend.dto.AuthResponseDto;
import com.buybeacon.backend.dto.AccountCodeRequestDto;
import com.buybeacon.backend.dto.CredentialsRequestDto;
import com.buybeacon.backend.service.AccountEmailService;
import com.buybeacon.backend.service.AuthService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@RestController
@RequestMapping("/api/auth")
@Tag(name = "Authentication", description = "Account registration and login")
public class AuthController {

    private final AuthService authService;
    private final ClientIpResolver clientIpResolver;
    private final AccountEmailService accountEmails;

    public AuthController(AuthService authService, ClientIpResolver clientIpResolver, AccountEmailService accountEmails) {
        this.authService = authService;
        this.clientIpResolver = clientIpResolver;
        this.accountEmails = accountEmails;
    }

    @PostMapping("/register")
    @Operation(summary = "Create an account", description = "Creates a USER account and returns an access token.")
    @ApiResponse(responseCode = "201", description = "Account created")
    @ApiResponse(responseCode = "400", description = "Invalid email or password format")
    @ApiResponse(responseCode = "409", description = "Email already used")
    @ApiResponse(responseCode = "202", description = "Email confirmation required")
    public ResponseEntity<AuthResponseDto> register(@RequestBody CredentialsRequestDto request,
                                                    HttpServletRequest httpRequest) {
        if (accountEmails.isEnabled()) {
            accountEmails.register(request.email(), request.password(), clientIpResolver.resolve(httpRequest));
            return ResponseEntity.accepted().build();
        }
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(authService.register(request.email(), request.password()));
    }

    @GetMapping("/options")
    public Map<String, Boolean> options() {
        return Map.of("accountEmailsEnabled", accountEmails.isEnabled());
    }

    @PostMapping("/register/confirm")
    public ResponseEntity<AuthResponseDto> confirmRegistration(@RequestBody AccountCodeRequestDto request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(accountEmails.confirmRegistration(request.email(), request.code()));
    }

    @PostMapping("/register/resend")
    public ResponseEntity<Void> resendRegistration(@RequestBody AccountCodeRequestDto request, HttpServletRequest httpRequest) {
        accountEmails.resendRegistration(request.email(), clientIpResolver.resolve(httpRequest));
        return ResponseEntity.accepted().build();
    }

    @PostMapping("/password-reset")
    public ResponseEntity<Void> requestPasswordReset(@RequestBody AccountCodeRequestDto request, HttpServletRequest httpRequest) {
        accountEmails.requestReset(request.email(), clientIpResolver.resolve(httpRequest));
        return ResponseEntity.accepted().build();
    }

    @PostMapping("/password-reset/confirm")
    public ResponseEntity<AuthResponseDto> confirmPasswordReset(@RequestBody AccountCodeRequestDto request) {
        return ResponseEntity.ok(accountEmails.confirmReset(request.email(), request.code(), request.newPassword()));
    }

    @PostMapping("/login")
    @Operation(summary = "Log in", description = "Returns an access token for an existing account.")
    @ApiResponse(responseCode = "200", description = "Logged in")
    @ApiResponse(responseCode = "400", description = "Missing email or password")
    @ApiResponse(responseCode = "401", description = "Invalid email or password")
    @ApiResponse(responseCode = "403", description = "Account disabled")
    @ApiResponse(responseCode = "429", description = "Too many failed attempts")
    public ResponseEntity<AuthResponseDto> login(@RequestBody CredentialsRequestDto request,
                                                 HttpServletRequest httpRequest) {
        return ResponseEntity.ok(authService.login(
                request.email(), request.password(), clientIpResolver.resolve(httpRequest)));
    }
}
