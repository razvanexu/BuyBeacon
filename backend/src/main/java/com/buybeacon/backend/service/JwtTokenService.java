package com.buybeacon.backend.service;

import com.buybeacon.backend.config.JwtProperties;
import com.buybeacon.backend.dto.AuthResponseDto;
import com.buybeacon.backend.entity.CompanyAccount;
import com.buybeacon.backend.entity.User;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;

@Service
public class JwtTokenService {

    public static final String ROLE_CLAIM = "role";
    public static final String TOKEN_VERSION_CLAIM = "ver";
    public static final String ACCOUNT_TYPE_CLAIM = "account_type";
    public static final String COMPANY_ACCOUNT_TYPE = "COMPANY";
    public static final String COMPANY_SUBJECT_PREFIX = "company:";

    private final JwtEncoder jwtEncoder;
    private final JwtProperties properties;
    private final Clock clock;

    public JwtTokenService(JwtEncoder jwtEncoder, JwtProperties properties, Clock clock) {
        this.jwtEncoder = jwtEncoder;
        this.properties = properties;
        this.clock = clock;
    }

    public static boolean hasVersion(Jwt jwt, int tokenVersion) {
        return jwt.getClaim(TOKEN_VERSION_CLAIM) instanceof Number number && number.longValue() == tokenVersion;
    }

    public AuthResponseDto issueToken(User user) {
        return issueToken(user.getId().toString(), user.getTokenVersion(), ROLE_CLAIM, user.getRole().name());
    }

    public AuthResponseDto issueToken(CompanyAccount account) {
        return issueToken(COMPANY_SUBJECT_PREFIX + account.getId(), account.getTokenVersion(),
                ACCOUNT_TYPE_CLAIM, COMPANY_ACCOUNT_TYPE);
    }

    private AuthResponseDto issueToken(String subject, int tokenVersion, String claim, String value) {
        Instant issuedAt = clock.instant().truncatedTo(ChronoUnit.SECONDS);
        Instant expiresAt = issuedAt.plus(properties.expiration());
        JwtClaimsSet claims = JwtClaimsSet.builder()
                .subject(subject)
                .claim(claim, value)
                .claim(TOKEN_VERSION_CLAIM, tokenVersion)
                .issuedAt(issuedAt)
                .expiresAt(expiresAt)
                .build();
        JwsHeader header = JwsHeader.with(MacAlgorithm.HS256).build();
        String token = jwtEncoder.encode(JwtEncoderParameters.from(header, claims)).getTokenValue();
        return new AuthResponseDto(token, expiresAt);
    }
}
