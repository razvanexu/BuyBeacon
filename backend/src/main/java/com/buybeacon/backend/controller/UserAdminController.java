package com.buybeacon.backend.controller;

import com.buybeacon.backend.dto.UpdateUserRequestDto;
import com.buybeacon.backend.dto.UserAccountDto;
import com.buybeacon.backend.service.UserAdminService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.security.Principal;
import java.util.List;

@RestController
@RequestMapping("/api/admin/users")
@Tag(name = "User administration", description = "Accounts, for admins only")
public class UserAdminController {

    private final UserAdminService userAdminService;

    public UserAdminController(UserAdminService userAdminService) {
        this.userAdminService = userAdminService;
    }

    @GetMapping
    @Operation(summary = "List the accounts", description = "In the order they were created.")
    @ApiResponse(responseCode = "200", description = "All accounts")
    @ApiResponse(responseCode = "401", description = "Not logged in")
    @ApiResponse(responseCode = "403", description = "Not an admin")
    public List<UserAccountDto> getUsers() {
        return userAdminService.getUsers();
    }

    @PutMapping("/{id}")
    @Operation(summary = "Change the role of an account, disable it or enable it",
            description = "Disabling an account invalidates every token issued before.")
    @ApiResponse(responseCode = "200", description = "Account updated")
    @ApiResponse(responseCode = "400", description = "Nothing to change or unknown role")
    @ApiResponse(responseCode = "401", description = "Not logged in")
    @ApiResponse(responseCode = "403", description = "Not an admin")
    @ApiResponse(responseCode = "404", description = "No such account")
    @ApiResponse(responseCode = "409", description = "The account belongs to the caller")
    public UserAccountDto updateUser(@PathVariable long id,
                                     @RequestBody UpdateUserRequestDto request,
                                     Principal principal) {
        return userAdminService.updateUser(
                Long.parseLong(principal.getName()), id, request.role(), request.enabled());
    }
}
