package com.buybeacon.backend.service;

import com.buybeacon.backend.entity.Company;
import com.buybeacon.backend.exception.ApiException;
import com.buybeacon.backend.exception.ErrorCode;
import com.buybeacon.backend.model.CompanyRole;
import com.buybeacon.backend.model.CompanySession;
import com.buybeacon.backend.repository.CompanyAccountRepository;
import com.buybeacon.backend.repository.CompanyRepository;
import com.buybeacon.backend.repository.StoreRepository;
import org.springframework.stereotype.Component;

@Component
public class CompanyAccess {

    record Scope(long companyId, long accountId, CompanyRole role) {

        boolean isAdmin() {
            return role == CompanyRole.ADMIN;
        }
    }

    private final CompanyRepository companyRepository;
    private final CompanyAccountRepository accountRepository;
    private final StoreRepository storeRepository;

    public CompanyAccess(CompanyRepository companyRepository, CompanyAccountRepository accountRepository,
                         StoreRepository storeRepository) {
        this.companyRepository = companyRepository;
        this.accountRepository = accountRepository;
        this.storeRepository = storeRepository;
    }

    public long requireAdmin(CompanySession session) {
        Scope scope = scope(session);
        if (!scope.isAdmin()) {
            throw new ApiException(ErrorCode.ACCESS_DENIED);
        }
        return scope.companyId();
    }

    Scope scope(CompanySession session) {
        return accountRepository.findState(session.accountId())
                .filter(account -> account.enabled() && account.tokenVersion() == session.tokenVersion())
                .map(account -> new Scope(account.companyId(), session.accountId(), account.role()))
                .orElseThrow(() -> new ApiException(ErrorCode.LOGIN_REQUIRED));
    }

    void requireStore(Scope scope, long storeId) {
        boolean isAllowed = scope.isAdmin()
                ? storeRepository.existsByIdAndCompanyId(storeId, scope.companyId())
                : storeRepository.existsByIdAndManagerId(storeId, scope.accountId());
        if (!isAllowed) {
            throw new ApiException(ErrorCode.STORE_NOT_FOUND);
        }
    }

    Company lockAsAdmin(CompanySession session) {
        Company company = lockCompany(requireAdmin(session));
        scope(session);
        return company;
    }

    Scope lock(CompanySession session) {
        lockCompany(scope(session).companyId());
        return scope(session);
    }

    private Company lockCompany(long companyId) {
        return companyRepository.findByIdForUpdate(companyId)
                .filter(Company::isEnabled)
                .orElseThrow(() -> new ApiException(ErrorCode.LOGIN_REQUIRED));
    }
}
