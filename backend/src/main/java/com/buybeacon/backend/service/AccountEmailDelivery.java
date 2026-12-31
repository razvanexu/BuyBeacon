package com.buybeacon.backend.service;

import com.buybeacon.backend.exception.ApiException;
import com.buybeacon.backend.exception.ErrorCode;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionalEventListener;

@Component
public class AccountEmailDelivery {

    public record PendingDelivery(String recipient, AccountEmails message) {}

    private final EmailSender sender;
    private final ApplicationEventPublisher events;

    public AccountEmailDelivery(EmailSender sender, ApplicationEventPublisher events) {
        this.sender = sender;
        this.events = events;
    }

    public boolean isConfigured() {
        return sender.isConfigured();
    }

    public void send(String recipient, AccountEmails message) {
        if (!isConfigured()) {
            throw new ApiException(ErrorCode.EMAIL_UNAVAILABLE);
        }
        sender.send(recipient, message.subject(), message.text(), message.html());
    }

    public void sendAfterCommit(String recipient, AccountEmails message) {
        events.publishEvent(new PendingDelivery(recipient, message));
    }

    @Async("accountMailExecutor")
    @TransactionalEventListener
    public void deliver(PendingDelivery delivery) {
        try {
            send(delivery.recipient(), delivery.message());
        } catch (ApiException ignored) {
        }
    }
}
