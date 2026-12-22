package com.buybeacon.backend.service;

public interface EmailSender {
    boolean isConfigured();

    void send(String recipient, String subject, String text, String html);
}
