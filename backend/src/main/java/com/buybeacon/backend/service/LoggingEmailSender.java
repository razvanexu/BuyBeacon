package com.buybeacon.backend.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class LoggingEmailSender implements EmailSender {

    private static final Logger logger = LoggerFactory.getLogger(LoggingEmailSender.class);

    @Override
    public boolean isConfigured() {
        return false;
    }

    @Override
    public void send(String recipient, String subject, String text, String html) {
        logger.info("Account email suppressed: {}", subject);
    }
}
