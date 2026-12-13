package com.buybeacon.backend.config;

import com.buybeacon.backend.entity.User;
import com.buybeacon.backend.repository.UserRepository;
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
public class AccountAuthenticationConverter implements Converter<Jwt, AbstractAuthenticationToken> {

    private final UserRepository userRepository;

    public AccountAuthenticationConverter(UserRepository userRepository) {
        this.userRepository = userRepository;
    }

    @Override
    public AbstractAuthenticationToken convert(Jwt jwt) {
        User user = userRepository.findById(Long.valueOf(jwt.getSubject()))
                .filter(User::isEnabled)
                .filter(found -> hasCurrentVersion(jwt, found))
                .orElseThrow(() -> new InvalidBearerTokenException("Account is missing or disabled, or the token was revoked"));
        return new JwtAuthenticationToken(jwt, List.of(new SimpleGrantedAuthority("ROLE_" + user.getRole().name())));
    }

    private boolean hasCurrentVersion(Jwt jwt, User user) {
        Object version = jwt.getClaim(JwtTokenService.TOKEN_VERSION_CLAIM);
        return version instanceof Number number && number.longValue() == user.getTokenVersion();
    }
}
