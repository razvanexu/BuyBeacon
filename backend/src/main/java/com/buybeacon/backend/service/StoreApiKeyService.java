package com.buybeacon.backend.service;

import com.buybeacon.backend.dto.StoreApiKeyDto;
import com.buybeacon.backend.entity.Store;
import com.buybeacon.backend.exception.ApiException;
import com.buybeacon.backend.exception.ErrorCode;
import com.buybeacon.backend.model.CompanySession;
import com.buybeacon.backend.model.StoreStatus;
import com.buybeacon.backend.repository.StoreRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;

@Service
public class StoreApiKeyService {

    private static final String KEY_PREFIX = "bb_";

    private final StoreRepository storeRepository;
    private final CompanyAccess companyAccess;
    private final LoginAttemptLimiter attemptLimiter;
    private final Clock clock;

    public StoreApiKeyService(StoreRepository storeRepository, CompanyAccess companyAccess,
                              LoginAttemptLimiter attemptLimiter, Clock clock) {
        this.storeRepository = storeRepository;
        this.companyAccess = companyAccess;
        this.attemptLimiter = attemptLimiter;
        this.clock = clock;
    }

    @Transactional
    public StoreApiKeyDto createKey(CompanySession session, long storeId, boolean replace) {
        lockCompanyOf(session, storeId);
        if (!replace && storeRepository.existsByIdAndApiKeyHashIsNotNull(storeId)) {
            throw new ApiException(ErrorCode.API_KEY_EXISTS);
        }
        String key = KEY_PREFIX + SecretTokens.create();
        Instant createdAt = clock.instant().truncatedTo(ChronoUnit.MICROS);
        storeRepository.saveApiKey(storeId, hash(key), createdAt);
        return new StoreApiKeyDto(key, createdAt);
    }

    @Transactional
    public void deleteKey(CompanySession session, long storeId) {
        lockCompanyOf(session, storeId);
        storeRepository.saveApiKey(storeId, null, null);
    }

    private void lockCompanyOf(CompanySession session, long storeId) {
        long companyId = companyAccess.lockAsAdmin(session).getId();
        if (!storeRepository.existsByIdAndCompanyId(storeId, companyId)) {
            throw new ApiException(ErrorCode.STORE_NOT_FOUND);
        }
    }

    long findStoreId(String key, String clientIp) {
        if (attemptLimiter.isBlocked(PasswordCheck.STORE_API_KEY, clientIp)) {
            throw new ApiException(ErrorCode.TOO_MANY_ATTEMPTS);
        }
        return storeRepository.findByApiKeyHash(hash(key))
                .map(this::requireEnabled)
                .map(Store::getId)
                .orElseThrow(() -> {
                    attemptLimiter.addFailure(PasswordCheck.STORE_API_KEY, clientIp);
                    return new ApiException(ErrorCode.INVALID_API_KEY);
                });
    }

    Store lockStore(String key) {
        return storeRepository.findByApiKeyHashForUpdate(hash(key))
                .map(this::requireEnabled)
                .orElseThrow(() -> new ApiException(ErrorCode.INVALID_API_KEY));
    }

    private Store requireEnabled(Store store) {
        if (!store.getCompany().isEnabled()) {
            throw new ApiException(ErrorCode.ACCOUNT_DISABLED, "The company of this store is disabled.");
        }
        if (store.getStatus() == StoreStatus.DISABLED) {
            throw new ApiException(ErrorCode.STORE_DISABLED, "An admin disabled this store.");
        }
        return store;
    }

    private String hash(String key) {
        return SecretTokens.hash(key == null ? "" : key);
    }
}
