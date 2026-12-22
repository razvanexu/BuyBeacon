package com.buybeacon.backend.service;

import com.buybeacon.backend.exception.ApiException;
import com.buybeacon.backend.exception.ErrorCode;
import jakarta.mail.MessagingException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.mail.MailException;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;

import java.nio.charset.StandardCharsets;

public class SmtpEmailSender implements EmailSender {

    private static final Logger logger = LoggerFactory.getLogger(SmtpEmailSender.class);
    private final JavaMailSender sender;
    private final String from;
    private final String replyTo;

    public SmtpEmailSender(JavaMailSender sender, String from, String replyTo) {
        this.sender = sender;
        this.from = from;
        this.replyTo = replyTo;
    }

    @Override
    public boolean isConfigured() {
        return true;
    }

    @Override
    public void send(String recipient, String subject, String text, String html) {
        try {
            var message = sender.createMimeMessage();
            var helper = new MimeMessageHelper(message, true, StandardCharsets.UTF_8.name());
            helper.setFrom(from);
            helper.setReplyTo(replyTo);
            helper.setTo(recipient);
            helper.setSubject(subject);
            helper.setText(text, html);
            sender.send(message);
        } catch (MessagingException | MailException e) {
            logger.warn("Account email delivery failed: {}", e.getClass().getSimpleName());
            throw new ApiException(ErrorCode.EMAIL_UNAVAILABLE);
        }
    }
}
