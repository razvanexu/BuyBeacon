package com.buybeacon.backend.controller;

import com.buybeacon.backend.dto.CompanyManagerDto;
import com.buybeacon.backend.dto.SaveManagerRequestDto;
import com.buybeacon.backend.service.CompanyManagerService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.HttpStatus;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/company/managers")
@Tag(name = "Store managers", description = "People who handle the products of some stores, for the company admin only")
public class CompanyManagerController {

    private final CompanyManagerService managerService;

    public CompanyManagerController(CompanyManagerService managerService) {
        this.managerService = managerService;
    }

    @GetMapping
    @Operation(summary = "List the store managers of the company", description = "In the order of their names.")
    @ApiResponse(responseCode = "200", description = "All managers of the company")
    @ApiResponse(responseCode = "403", description = "Not the company admin")
    public List<CompanyManagerDto> getManagers(JwtAuthenticationToken authentication) {
        return managerService.getManagers(CompanySessions.from(authentication));
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Add a store manager",
            description = "Emails a link, valid for 3 days, where the manager chooses a password.")
    @ApiResponse(responseCode = "201", description = "Manager added")
    @ApiResponse(responseCode = "400", description = "Invalid name, email or phone")
    @ApiResponse(responseCode = "403", description = "Not the company admin, or account emails are disabled")
    @ApiResponse(responseCode = "409", description = "Another account uses this email")
    @ApiResponse(responseCode = "503", description = "The email could not be sent, nothing was saved")
    public CompanyManagerDto addManager(@RequestBody SaveManagerRequestDto request,
                                        JwtAuthenticationToken authentication) {
        return managerService.addManager(CompanySessions.from(authentication), request);
    }

    @PatchMapping("/{id}")
    @Operation(summary = "Change a store manager",
            description = "Missing values stay unchanged. A disabled manager is logged out at once and cannot log in. After a change of the "
                    + "email the old password stops working and the new address gets a link, unless the manager is disabled.")
    @ApiResponse(responseCode = "200", description = "Manager saved")
    @ApiResponse(responseCode = "400", description = "Invalid name, email or phone")
    @ApiResponse(responseCode = "403", description = "Not the company admin, or a new email while account emails are disabled")
    @ApiResponse(responseCode = "404", description = "The company has no such manager")
    @ApiResponse(responseCode = "409", description = "Another account uses this email")
    @ApiResponse(responseCode = "503", description = "The email could not be sent, nothing was saved")
    public CompanyManagerDto updateManager(@PathVariable long id,
                                           @RequestBody SaveManagerRequestDto request,
                                           JwtAuthenticationToken authentication) {
        return managerService.updateManager(CompanySessions.from(authentication), id, request);
    }

    @PostMapping("/{id}/password-link")
    @ResponseStatus(HttpStatus.ACCEPTED)
    @Operation(summary = "Email the password link again", description = "At most one a minute and 5 an hour.")
    @ApiResponse(responseCode = "202", description = "Link sent")
    @ApiResponse(responseCode = "403", description = "Not the company admin, a disabled manager, or account emails are disabled")
    @ApiResponse(responseCode = "404", description = "The company has no such manager")
    @ApiResponse(responseCode = "429", description = "Too many links for this email")
    @ApiResponse(responseCode = "503", description = "The email could not be sent")
    public void sendLink(@PathVariable long id, JwtAuthenticationToken authentication) {
        managerService.sendLink(CompanySessions.from(authentication), id);
    }
}
