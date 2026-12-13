package com.buybeacon.backend.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties("auth.admin")
public record AdminProperties(String email, String password) {

    public boolean isConfigured() {
        return email != null && !email.isBlank() && password != null && !password.isBlank();
    }
}
