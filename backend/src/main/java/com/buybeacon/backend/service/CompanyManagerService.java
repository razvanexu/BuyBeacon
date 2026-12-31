package com.buybeacon.backend.service;

import com.buybeacon.backend.dto.CompanyManagerDto;
import com.buybeacon.backend.dto.SaveManagerRequestDto;
import com.buybeacon.backend.entity.Company;
import com.buybeacon.backend.entity.CompanyAccount;
import com.buybeacon.backend.exception.ApiException;
import com.buybeacon.backend.exception.ErrorCode;
import com.buybeacon.backend.model.CompanyRole;
import com.buybeacon.backend.model.CompanySession;
import com.buybeacon.backend.repository.CompanyAccountRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.util.List;
import java.util.regex.Pattern;

@Service
public class CompanyManagerService {

    private static final int MAX_NAME_LENGTH = 100;
    private static final Pattern PHONE = Pattern.compile("\\+?[0-9 ().-]{6,29}");

    private final CompanyAccountRepository accountRepository;
    private final CompanyAccountService accountService;
    private final CredentialRules credentialRules;
    private final CompanyAccess companyAccess;
    private final Clock clock;

    public CompanyManagerService(CompanyAccountRepository accountRepository,
                                 CompanyAccountService accountService,
                                 CredentialRules credentialRules,
                                 CompanyAccess companyAccess,
                                 Clock clock) {
        this.accountRepository = accountRepository;
        this.accountService = accountService;
        this.credentialRules = credentialRules;
        this.companyAccess = companyAccess;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public List<CompanyManagerDto> getManagers(CompanySession session) {
        return accountRepository.findByCompanyIdAndRoleOrderByNameAscIdAsc(
                        companyAccess.requireAdmin(session), CompanyRole.MANAGER).stream()
                .map(CompanyManagerDto::from)
                .toList();
    }

    @Transactional
    public CompanyManagerDto addManager(CompanySession session, SaveManagerRequestDto request) {
        Company company = companyAccess.lockAsAdmin(session);
        CompanyAccount manager = CompanyAccount.manager(company, validName(request.name()),
                credentialRules.validateEmail(request.email()), validPhone(request.phone()), clock.instant());
        accountService.create(manager);
        return CompanyManagerDto.from(manager);
    }

    @Transactional
    public CompanyManagerDto updateManager(CompanySession session, long managerId, SaveManagerRequestDto request) {
        CompanyAccount manager = findManager(session, managerId);
        manager.setContact(request.name() == null ? manager.getName() : validName(request.name()),
                request.phone() == null ? manager.getPhone() : validPhone(request.phone()));
        if (request.enabled() != null) {
            manager.setEnabled(request.enabled());
        }
        if (request.email() != null) {
            accountService.changeEmail(manager, request.email());
        }
        return CompanyManagerDto.from(manager);
    }

    @Transactional
    public void sendLink(CompanySession session, long managerId) {
        accountService.sendLinkAgain(findManager(session, managerId));
    }

    private CompanyAccount findManager(CompanySession session, long managerId) {
        return accountRepository.findManager(managerId, companyAccess.lockAsAdmin(session).getId())
                .orElseThrow(() -> new ApiException(ErrorCode.MANAGER_NOT_FOUND));
    }

    private String validName(String name) {
        return TextInput.singleLine(name, MAX_NAME_LENGTH)
                .orElseThrow(() -> new ApiException(ErrorCode.INVALID_MANAGER));
    }

    private String validPhone(String phone) {
        if (phone == null || phone.isBlank()) {
            return null;
        }
        String clean = phone.strip();
        if (!PHONE.matcher(clean).matches()) {
            throw new ApiException(ErrorCode.INVALID_PHONE);
        }
        return clean;
    }
}
