package com.buybeacon.backend.controller;

import com.buybeacon.backend.dto.AuthResponseDto;
import com.buybeacon.backend.dto.CredentialsRequestDto;
import com.buybeacon.backend.service.AuthService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/auth")
@Tag(name = "Authentication", description = "Account registration and login")
public class AuthController {

    private static final String CLOUDFLARE_IP_HEADER = "CF-Connecting-IP";

    private final AuthService authService;

    public AuthController(AuthService authService) {
        this.authService = authService;
    }

    @PostMapping("/register")
    @Operation(summary = "Create an account", description = "Creates a USER account and returns an access token.")
    @ApiResponse(responseCode = "201", description = "Account created")
    @ApiResponse(responseCode = "400", description = "Invalid email or password format")
    @ApiResponse(responseCode = "409", description = "Email already used")
    public ResponseEntity<AuthResponseDto> register(@RequestBody CredentialsRequestDto request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(authService.register(request.email(), request.password()));
    }

    @PostMapping("/login")
    @Operation(summary = "Log in", description = "Returns an access token for an existing account.")
    @ApiResponse(responseCode = "200", description = "Logged in")
    @ApiResponse(responseCode = "400", description = "Missing email or password")
    @ApiResponse(responseCode = "401", description = "Invalid email or password")
    @ApiResponse(responseCode = "429", description = "Too many failed attempts")
    public ResponseEntity<AuthResponseDto> login(@RequestBody CredentialsRequestDto request,
                                                 HttpServletRequest httpRequest) {
        return ResponseEntity.ok(authService.login(request.email(), request.password(), clientIp(httpRequest)));
    }

    private String clientIp(HttpServletRequest request) {
        String cloudflareIp = request.getHeader(CLOUDFLARE_IP_HEADER);
        return cloudflareIp == null || cloudflareIp.isBlank() ? request.getRemoteAddr() : cloudflareIp;
    }
}
