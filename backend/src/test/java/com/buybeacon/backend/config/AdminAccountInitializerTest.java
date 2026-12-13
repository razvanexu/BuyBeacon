package com.buybeacon.backend.config;

import com.buybeacon.backend.entity.User;
import com.buybeacon.backend.exception.ApiException;
import com.buybeacon.backend.model.UserRole;
import com.buybeacon.backend.service.AccountService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;

import java.time.Instant;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AdminAccountInitializerTest {

    private static final String EMAIL = "admin@example.com";
    private static final String PASSWORD = "parola-admin";

    @Mock
    private AccountService accountService;

    @Test
    void createsTheConfiguredAdmin() {
        when(accountService.findByEmail(EMAIL)).thenReturn(Optional.empty());

        run(EMAIL, PASSWORD);

        verify(accountService).create(EMAIL, PASSWORD, UserRole.ADMIN);
    }

    @Test
    void doesNothingWithoutEmailOrPassword() {
        run("", PASSWORD);
        run(EMAIL, null);

        verifyNoInteractions(accountService);
    }

    @Test
    void leavesAnExistingAccountUnchanged() {
        when(accountService.findByEmail(EMAIL))
                .thenReturn(Optional.of(new User(EMAIL, "hash", UserRole.USER, Instant.now())));

        run(EMAIL, PASSWORD);

        verify(accountService, never()).create(any(), any(), any());
    }

    @Test
    void anInvalidPasswordDoesNotStopTheApplication() {
        when(accountService.findByEmail(EMAIL)).thenReturn(Optional.empty());
        when(accountService.create(EMAIL, "scurta", UserRole.ADMIN))
                .thenThrow(new ApiException("Password must have at least 8 characters.", HttpStatus.BAD_REQUEST));

        assertThatCode(() -> run(EMAIL, "scurta")).doesNotThrowAnyException();
    }

    private void run(String email, String password) {
        new AdminAccountInitializer(new AdminProperties(email, password), accountService).run(null);
    }
}
