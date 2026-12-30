package com.buybeacon.backend.service;

import com.buybeacon.backend.entity.Company;
import com.buybeacon.backend.exception.ApiException;
import com.buybeacon.backend.exception.ErrorCode;
import com.buybeacon.backend.model.CompanySession;
import com.buybeacon.backend.repository.CompanyAccountRepository;
import com.buybeacon.backend.repository.CompanyRepository;
import org.springframework.stereotype.Component;

@Component
class CompanyAccess {

    private final CompanyRepository companyRepository;
    private final CompanyAccountRepository accountRepository;

    CompanyAccess(CompanyRepository companyRepository, CompanyAccountRepository accountRepository) {
        this.companyRepository = companyRepository;
        this.accountRepository = accountRepository;
    }

    long companyId(CompanySession session) {
        return accountRepository.findCompanyId(session.accountId())
                .orElseThrow(() -> new ApiException(ErrorCode.LOGIN_REQUIRED));
    }

    Company lockActiveCompany(CompanySession session) {
        Company company = companyRepository.findByIdForUpdate(companyId(session))
                .filter(Company::isEnabled)
                .orElseThrow(() -> new ApiException(ErrorCode.LOGIN_REQUIRED));
        accountRepository.findTokenVersion(session.accountId())
                .filter(version -> version == session.tokenVersion())
                .orElseThrow(() -> new ApiException(ErrorCode.LOGIN_REQUIRED));
        return company;
    }
}
