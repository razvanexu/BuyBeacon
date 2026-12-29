package com.buybeacon.backend.controller;

import com.buybeacon.backend.model.CompanySession;
import com.buybeacon.backend.service.JwtTokenService;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;

final class CompanySessions {

    private CompanySessions() {
    }

    static CompanySession from(JwtAuthenticationToken authentication) {
        Number tokenVersion = authentication.getToken().getClaim(JwtTokenService.TOKEN_VERSION_CLAIM);
        return new CompanySession(Long.parseLong(authentication.getName()), tokenVersion.intValue());
    }
}
