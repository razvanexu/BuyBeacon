package com.buybeacon.backend.service;

import com.buybeacon.backend.dto.SaveStoreRequestDto;
import com.buybeacon.backend.dto.StoreDto;
import com.buybeacon.backend.entity.Company;
import com.buybeacon.backend.entity.Store;
import com.buybeacon.backend.exception.ApiException;
import com.buybeacon.backend.exception.ErrorCode;
import com.buybeacon.backend.model.CompanySession;
import com.buybeacon.backend.model.NumberSetting;
import com.buybeacon.backend.model.StoreDetails;
import com.buybeacon.backend.repository.CompanyAccountRepository;
import com.buybeacon.backend.repository.CompanyRepository;
import com.buybeacon.backend.repository.StoreRepository;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.util.List;

@Service
public class StoreService {

    private static final int MAX_TEXT_LENGTH = 255;

    private final StoreRepository storeRepository;
    private final CompanyRepository companyRepository;
    private final CompanyAccountRepository accountRepository;
    private final AppSettingsService appSettingsService;
    private final Clock clock;

    public StoreService(StoreRepository storeRepository,
                        CompanyRepository companyRepository,
                        CompanyAccountRepository accountRepository,
                        AppSettingsService appSettingsService,
                        Clock clock) {
        this.storeRepository = storeRepository;
        this.companyRepository = companyRepository;
        this.accountRepository = accountRepository;
        this.appSettingsService = appSettingsService;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public List<StoreDto> getStores(CompanySession session) {
        return storeRepository.findByCompanyIdOrderById(companyId(session.accountId())).stream()
                .map(StoreDto::from)
                .toList();
    }

    @Transactional
    public StoreDto addStore(CompanySession session, SaveStoreRequestDto request) {
        StoreDetails details = validDetails(request);
        Company company = lockActiveCompany(session);
        long companyId = company.getId();
        checkNotAdded(companyId, details.shopId(), null);
        int maxStores = appSettingsService.number(NumberSetting.COMPANY_MAX_STORES);
        if (storeRepository.countByCompanyId(companyId) >= maxStores) {
            throw new ApiException(ErrorCode.STORE_LIMIT_EXCEEDED, "At most " + maxStores + " stores are allowed.");
        }
        return save(new Store(company, details, clock.instant()));
    }

    @Transactional
    public StoreDto updateStore(CompanySession session, long storeId, SaveStoreRequestDto request) {
        StoreDetails details = validDetails(request);
        long companyId = lockActiveCompany(session).getId();
        Store store = findStore(companyId, storeId, request.version());
        if (details.equals(store.getDetails())) {
            return StoreDto.from(store);
        }
        checkNotAdded(companyId, details.shopId(), storeId);
        store.submit(details, clock.instant());
        return save(store);
    }

    @Transactional
    public void deleteStore(CompanySession session, long storeId, Integer version) {
        storeRepository.delete(findStore(lockActiveCompany(session).getId(), storeId, version));
    }

    private long companyId(long accountId) {
        return accountRepository.findCompanyId(accountId)
                .orElseThrow(() -> new ApiException(ErrorCode.LOGIN_REQUIRED));
    }

    private Company lockActiveCompany(CompanySession session) {
        Company company = companyRepository.findByIdForUpdate(companyId(session.accountId()))
                .filter(Company::isEnabled)
                .orElseThrow(() -> new ApiException(ErrorCode.LOGIN_REQUIRED));
        accountRepository.findTokenVersion(session.accountId())
                .filter(version -> version == session.tokenVersion())
                .orElseThrow(() -> new ApiException(ErrorCode.LOGIN_REQUIRED));
        return company;
    }

    private Store findStore(long companyId, long storeId, Integer seenVersion) {
        if (seenVersion == null) {
            throw new ApiException(ErrorCode.MALFORMED_REQUEST);
        }
        Store store = storeRepository.findByIdAndCompanyIdForUpdate(storeId, companyId)
                .orElseThrow(() -> new ApiException(ErrorCode.STORE_NOT_FOUND));
        if (store.getVersion() != seenVersion) {
            throw new ApiException(ErrorCode.STORE_CHANGED);
        }
        return store;
    }

    private void checkNotAdded(long companyId, String shopId, Long ownStoreId) {
        if (shopId == null) {
            return;
        }
        storeRepository.findByCompanyIdAndShopId(companyId, shopId)
                .filter(found -> !found.getId().equals(ownStoreId))
                .ifPresent(found -> {
                    throw new ApiException(ErrorCode.STORE_ALREADY_ADDED);
                });
    }

    private StoreDto save(Store store) {
        try {
            return StoreDto.from(storeRepository.saveAndFlush(store));
        } catch (DataIntegrityViolationException e) {
            if (!UniqueKeys.isViolated(e, UniqueKeys.COMPANY_SHOP)) {
                throw e;
            }
            throw new ApiException(ErrorCode.STORE_ALREADY_ADDED);
        }
    }

    private StoreDetails validDetails(SaveStoreRequestDto request) {
        String shopId = request.shopId() == null || request.shopId().isBlank() ? null : request.shopId().strip();
        if (shopId != null && !ShopIds.isValid(shopId)) {
            throw invalid("The shop ID is not valid.");
        }
        return new StoreDetails(
                validText(request.name(), "name"),
                validText(request.address(), "address"),
                validCoordinate(request.latitude(), 90, "latitude"),
                validCoordinate(request.longitude(), 180, "longitude"),
                shopId);
    }

    private String validText(String value, String field) {
        return TextInput.singleLine(value, MAX_TEXT_LENGTH).orElseThrow(() -> invalid(
                "The store " + field + " must have 1 to " + MAX_TEXT_LENGTH + " characters on a single line."));
    }

    private double validCoordinate(Double value, int limit, String field) {
        if (value == null || !(Math.abs(value) <= limit)) {
            throw invalid("The " + field + " must be between -" + limit + " and " + limit + ".");
        }
        return value;
    }

    private ApiException invalid(String message) {
        return new ApiException(ErrorCode.INVALID_STORE, message);
    }
}
