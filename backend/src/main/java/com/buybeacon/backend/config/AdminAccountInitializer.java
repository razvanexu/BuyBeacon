package com.buybeacon.backend.config;

import com.buybeacon.backend.entity.User;
import com.buybeacon.backend.exception.ApiException;
import com.buybeacon.backend.model.UserRole;
import com.buybeacon.backend.service.AccountService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

import java.util.Optional;

@Component
public class AdminAccountInitializer implements ApplicationRunner {

    private static final Logger logger = LoggerFactory.getLogger(AdminAccountInitializer.class);

    private final AdminProperties properties;
    private final AccountService accountService;

    public AdminAccountInitializer(AdminProperties properties, AccountService accountService) {
        this.properties = properties;
        this.accountService = accountService;
    }

    @Override
    public void run(ApplicationArguments args) {
        if (!properties.isConfigured()) {
            logger.info("No admin account configured");
            return;
        }

        Optional<User> existing = accountService.findByEmail(properties.email());
        if (existing.isPresent()) {
            if (existing.get().getRole() != UserRole.ADMIN) {
                logger.warn("The configured admin email belongs to an account without the ADMIN role, left unchanged");
            }
            return;
        }

        try {
            accountService.create(properties.email(), properties.password(), UserRole.ADMIN);
            logger.info("Admin account created");
        } catch (ApiException e) {
            logger.error("Admin account was not created: {}", e.getMessage());
        }
    }
}
