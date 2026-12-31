package com.buybeacon.backend.config;

import com.buybeacon.backend.entity.CompanyAccount;
import com.buybeacon.backend.repository.CompanyAccountRepository;
import com.buybeacon.backend.service.JwtTokenService;
import org.springframework.core.convert.converter.Converter;
import org.springframework.security.authentication.AbstractAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.InvalidBearerTokenException;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.stereotype.Component;

import java.util.List;

@Component
public class CompanyAuthenticationConverter implements Converter<Jwt, AbstractAuthenticationToken> {

    private final CompanyAccountRepository accountRepository;

    public CompanyAuthenticationConverter(CompanyAccountRepository accountRepository) {
        this.accountRepository = accountRepository;
    }

    @Override
    public AbstractAuthenticationToken convert(Jwt jwt) {
        if (!JwtTokenService.COMPANY_ACCOUNT_TYPE.equals(jwt.getClaim(JwtTokenService.ACCOUNT_TYPE_CLAIM))) {
            throw new InvalidBearerTokenException("The token does not belong to a company account");
        }
        CompanyAccount account = accountRepository.findById(accountId(jwt))
                .filter(found -> found.isEnabled() && found.getCompany().isEnabled())
                .filter(found -> JwtTokenService.hasVersion(jwt, found.getTokenVersion()))
                .orElseThrow(() -> new InvalidBearerTokenException(
                        "Company account is missing or disabled, or the token was revoked"));
        return new JwtAuthenticationToken(jwt, List.of(new SimpleGrantedAuthority("ROLE_COMPANY")),
                account.getId().toString());
    }

    private Long accountId(Jwt jwt) {
        return Long.valueOf(jwt.getSubject().substring(JwtTokenService.COMPANY_SUBJECT_PREFIX.length()));
    }
}
