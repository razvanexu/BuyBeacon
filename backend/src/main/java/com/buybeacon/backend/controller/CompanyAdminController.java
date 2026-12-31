package com.buybeacon.backend.controller;

import com.buybeacon.backend.dto.CompanyDto;
import com.buybeacon.backend.dto.CompanyManagerDto;
import com.buybeacon.backend.dto.CreateCompanyRequestDto;
import com.buybeacon.backend.dto.PasswordLinkRequestDto;
import com.buybeacon.backend.dto.UpdateCompanyRequestDto;
import com.buybeacon.backend.service.CompanyAdminService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.security.Principal;
import java.util.List;

@RestController
@RequestMapping("/api/admin/companies")
@Tag(name = "Company administration", description = "Companies and their accounts, for admins only")
public class CompanyAdminController {

    private final CompanyAdminService companyAdminService;

    public CompanyAdminController(CompanyAdminService companyAdminService) {
        this.companyAdminService = companyAdminService;
    }

    @GetMapping
    @Operation(summary = "List the companies", description = "In the order they were created.")
    @ApiResponse(responseCode = "200", description = "All companies")
    public List<CompanyDto> getCompanies() {
        return companyAdminService.getCompanies();
    }

    @GetMapping("/{id}/managers")
    @Operation(summary = "List the store managers of a company", description = "Ordered by name.")
    @ApiResponse(responseCode = "200", description = "The managers, possibly none")
    @ApiResponse(responseCode = "404", description = "No such company")
    public List<CompanyManagerDto> getManagers(@PathVariable long id) {
        return companyAdminService.getManagers(id);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Create a company and its admin account",
            description = "Without a password, emails a link, valid for 3 days, where the company admin chooses one.")
    @ApiResponse(responseCode = "201", description = "Company created")
    @ApiResponse(responseCode = "400", description = "Invalid name, email or password")
    @ApiResponse(responseCode = "403", description = "No password was given and account emails are disabled")
    @ApiResponse(responseCode = "409", description = "Another account uses this email")
    @ApiResponse(responseCode = "503", description = "The email could not be sent, nothing was saved")
    public CompanyDto createCompany(@RequestBody CreateCompanyRequestDto request, Principal principal) {
        return companyAdminService.createCompany(
                Long.parseLong(principal.getName()), request.name(), request.email(), request.password());
    }

    @PatchMapping("/{id}")
    @Operation(summary = "Rename a company, disable it, enable it, set a new password or its stock limit",
            description = "Disabling a company or setting a new password invalidates every token issued before.")
    @ApiResponse(responseCode = "200", description = "Company updated")
    @ApiResponse(responseCode = "400", description = "Nothing to change, invalid name, password or stock limit")
    @ApiResponse(responseCode = "404", description = "No such company")
    public CompanyDto updateCompany(@PathVariable long id,
                                    @RequestBody UpdateCompanyRequestDto request,
                                    Principal principal) {
        return companyAdminService.updateCompany(Long.parseLong(principal.getName()), id,
                request.name(), request.enabled(), request.password(), request.stockDays());
    }

    @PutMapping("/{id}/email")
    @Operation(summary = "Change the email of the company admin",
            description = "The old password stops working and the new address gets a link, unless the company is disabled.")
    @ApiResponse(responseCode = "200", description = "Email changed, or already the same")
    @ApiResponse(responseCode = "400", description = "Invalid email")
    @ApiResponse(responseCode = "403", description = "Account emails are disabled")
    @ApiResponse(responseCode = "404", description = "No such company")
    @ApiResponse(responseCode = "409", description = "Another account uses this email")
    @ApiResponse(responseCode = "503", description = "The email could not be sent, nothing was saved")
    public CompanyDto changeEmail(@PathVariable long id,
                                  @RequestBody PasswordLinkRequestDto request,
                                  Principal principal) {
        return companyAdminService.changeEmail(Long.parseLong(principal.getName()), id, request.email());
    }

    @PostMapping("/{id}/password-link")
    @ResponseStatus(HttpStatus.ACCEPTED)
    @Operation(summary = "Email the password link to the company admin again",
            description = "At most one a minute and 5 an hour.")
    @ApiResponse(responseCode = "202", description = "Link sent")
    @ApiResponse(responseCode = "403", description = "The company or account emails are disabled")
    @ApiResponse(responseCode = "404", description = "No such company")
    @ApiResponse(responseCode = "429", description = "Too many links for this email")
    @ApiResponse(responseCode = "503", description = "The email could not be sent")
    public void sendLink(@PathVariable long id, Principal principal) {
        companyAdminService.sendLink(Long.parseLong(principal.getName()), id);
    }
}
