package com.buybeacon.backend.service;

import com.buybeacon.backend.dto.CompanyDto;
import com.buybeacon.backend.entity.Company;
import com.buybeacon.backend.entity.CompanyAccount;
import com.buybeacon.backend.entity.Store;
import com.buybeacon.backend.exception.ApiException;
import com.buybeacon.backend.exception.ErrorCode;
import com.buybeacon.backend.repository.CompanyAccountRepository;
import com.buybeacon.backend.repository.CompanyRepository;
import com.buybeacon.backend.repository.ShoppingListItemRepository;
import com.buybeacon.backend.repository.StoreRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.util.List;

@Service
public class CompanyAdminService {

    private static final Logger logger = LoggerFactory.getLogger(CompanyAdminService.class);
    private static final int MAX_NAME_LENGTH = 255;
    private static final int GENERAL_STOCK_LIMIT = 0;
    private static final int MAX_STOCK_DAYS = 365;

    private final CompanyRepository companyRepository;
    private final CompanyAccountRepository accountRepository;
    private final StoreRepository storeRepository;
    private final ShoppingListItemRepository itemRepository;
    private final CredentialRules credentialRules;
    private final PasswordEncoder passwordEncoder;
    private final LoginAttemptLimiter loginAttemptLimiter;
    private final Clock clock;

    public CompanyAdminService(CompanyRepository companyRepository,
                               CompanyAccountRepository accountRepository,
                               StoreRepository storeRepository,
                               ShoppingListItemRepository itemRepository,
                               CredentialRules credentialRules,
                               PasswordEncoder passwordEncoder,
                               LoginAttemptLimiter loginAttemptLimiter,
                               Clock clock) {
        this.companyRepository = companyRepository;
        this.accountRepository = accountRepository;
        this.storeRepository = storeRepository;
        this.itemRepository = itemRepository;
        this.credentialRules = credentialRules;
        this.passwordEncoder = passwordEncoder;
        this.loginAttemptLimiter = loginAttemptLimiter;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public List<CompanyDto> getCompanies() {
        return accountRepository.findAllByOrderByCompanyId().stream().map(CompanyDto::from).toList();
    }

    @Transactional
    public CompanyDto createCompany(long adminId, String name, String email, String password) {
        String cleanName = validName(name);
        String normalizedEmail = credentialRules.validateEmail(email);
        credentialRules.validatePassword(password);
        if (accountRepository.existsByEmail(normalizedEmail)) {
            throw new ApiException(ErrorCode.EMAIL_ALREADY_USED);
        }
        Instant now = clock.instant();
        Company company = companyRepository.save(new Company(cleanName, now));
        CompanyAccount account = new CompanyAccount(company, normalizedEmail, passwordEncoder.encode(password), now);
        try {
            accountRepository.saveAndFlush(account);
        } catch (DataIntegrityViolationException e) {
            if (!UniqueKeys.isViolated(e, UniqueKeys.COMPANY_EMAIL)) {
                throw e;
            }
            throw new ApiException(ErrorCode.EMAIL_ALREADY_USED);
        }
        logger.info("Admin {} created company {}", adminId, company.getId());
        return CompanyDto.from(account);
    }

    @Transactional
    public CompanyDto updateCompany(
            long adminId, long companyId, String name, Boolean enabled, String password, Integer stockDays) {
        if (name == null && enabled == null && password == null && stockDays == null) {
            throw new ApiException(ErrorCode.MALFORMED_REQUEST);
        }
        if (stockDays != null && (stockDays < GENERAL_STOCK_LIMIT || stockDays > MAX_STOCK_DAYS)) {
            throw new ApiException(ErrorCode.INVALID_STOCK_DAYS);
        }
        String cleanName = name == null ? null : validName(name);
        if (password != null) {
            credentialRules.validatePassword(password);
        }
        Company company = companyRepository.findByIdForUpdate(companyId)
                .orElseThrow(() -> new ApiException(ErrorCode.COMPANY_NOT_FOUND));
        CompanyAccount account = accountRepository.findByCompanyId(companyId)
                .orElseThrow(() -> new ApiException(ErrorCode.COMPANY_NOT_FOUND));
        if (cleanName != null) {
            company.setName(cleanName);
        }
        if (stockDays != null) {
            company.setStockDays(stockDays == GENERAL_STOCK_LIMIT ? null : stockDays);
        }
        if (enabled != null) {
            boolean wasEnabled = company.isEnabled();
            company.setEnabled(enabled);
            if (wasEnabled && !enabled) {
                account.revokeTokens();
                clearTargetShops(companyId);
            } else if (!wasEnabled && enabled) {
                updateTargetShops(companyId);
            }
        }
        if (password != null) {
            account.changePassword(passwordEncoder.encode(password));
            loginAttemptLimiter.clearAccountAfterCommit(account.getEmail(), PasswordCheck.COMPANY_LOGIN);
        }
        logger.info("Admin {} updated company {}: enabled {}, password changed {}, stock days {}",
                adminId, companyId, company.isEnabled(), password != null, company.getStockDays());
        return CompanyDto.from(account);
    }

    private void updateTargetShops(long companyId) {
        storeRepository.findByCompanyIdForUpdate(companyId).stream()
                .filter(Store::isPublic)
                .forEach(itemRepository::updateTargetStore);
    }

    private void clearTargetShops(long companyId) {
        List<String> shopIds = storeRepository.findByCompanyIdForUpdate(companyId).stream()
                .map(Store::getOwnId)
                .toList();
        if (!shopIds.isEmpty()) {
            itemRepository.clearTargetShops(shopIds);
        }
    }

    private String validName(String name) {
        return TextInput.singleLine(name, MAX_NAME_LENGTH)
                .orElseThrow(() -> new ApiException(ErrorCode.INVALID_COMPANY));
    }
}
