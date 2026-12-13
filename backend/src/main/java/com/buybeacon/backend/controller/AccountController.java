package com.buybeacon.backend.controller;

import com.buybeacon.backend.dto.AuthResponseDto;
import com.buybeacon.backend.dto.ChangePasswordRequestDto;
import com.buybeacon.backend.service.AuthService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.security.Principal;

@RestController
@RequestMapping("/api/me")
@Tag(name = "Account", description = "Actions on the logged-in account")
public class AccountController {

    private final AuthService authService;
    private final ClientIpResolver clientIpResolver;

    public AccountController(AuthService authService, ClientIpResolver clientIpResolver) {
        this.authService = authService;
        this.clientIpResolver = clientIpResolver;
    }

    @PutMapping("/password")
    @Operation(summary = "Change the password",
            description = "Invalidates every token issued before and returns a new one.")
    @ApiResponse(responseCode = "200", description = "Password changed")
    @ApiResponse(responseCode = "400", description = "Wrong current password or invalid new password")
    @ApiResponse(responseCode = "401", description = "Not logged in")
    @ApiResponse(responseCode = "429", description = "Too many failed attempts")
    public ResponseEntity<AuthResponseDto> changePassword(@RequestBody ChangePasswordRequestDto request,
                                                          Principal principal,
                                                          HttpServletRequest httpRequest) {
        return ResponseEntity.ok(authService.changePassword(
                Long.parseLong(principal.getName()),
                request.currentPassword(),
                request.newPassword(),
                clientIpResolver.resolve(httpRequest)));
    }
}
