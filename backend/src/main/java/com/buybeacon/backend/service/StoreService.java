package com.buybeacon.backend.service;

import com.buybeacon.backend.dto.SaveStoreRequestDto;
import com.buybeacon.backend.dto.StoreDto;
import com.buybeacon.backend.entity.Company;
import com.buybeacon.backend.entity.CompanyAccount;
import com.buybeacon.backend.entity.Store;
import com.buybeacon.backend.exception.ApiException;
import com.buybeacon.backend.exception.ErrorCode;
import com.buybeacon.backend.model.CompanySession;
import com.buybeacon.backend.model.StoreDetails;
import com.buybeacon.backend.model.StoreStatus;
import com.buybeacon.backend.repository.CompanyAccountRepository;
import com.buybeacon.backend.repository.ShoppingListItemRepository;
import com.buybeacon.backend.repository.StoreRepository;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Clock;
import java.util.List;

@Service
public class StoreService {

    private static final int MAX_TEXT_LENGTH = 255;

    private final StoreRepository storeRepository;
    private final CompanyAccountRepository accountRepository;
    private final ShoppingListItemRepository itemRepository;
    private final CompanyAccess companyAccess;
    private final MapShopFinder mapShopFinder;
    private final TransactionTemplate transactionTemplate;
    private final Clock clock;

    public StoreService(StoreRepository storeRepository,
                        CompanyAccountRepository accountRepository,
                        ShoppingListItemRepository itemRepository,
                        CompanyAccess companyAccess,
                        MapShopFinder mapShopFinder,
                        TransactionTemplate transactionTemplate,
                        Clock clock) {
        this.storeRepository = storeRepository;
        this.accountRepository = accountRepository;
        this.itemRepository = itemRepository;
        this.companyAccess = companyAccess;
        this.mapShopFinder = mapShopFinder;
        this.transactionTemplate = transactionTemplate;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public List<StoreDto> getStores(CompanySession session) {
        CompanyAccess.Scope scope = companyAccess.scope(session);
        List<Store> stores = scope.isAdmin()
                ? storeRepository.findByCompanyIdOrderById(scope.companyId())
                : storeRepository.findByManagerIdOrderById(scope.accountId());
        return stores.stream()
                .map(StoreDto::from)
                .toList();
    }

    public StoreDto addStore(CompanySession session, SaveStoreRequestDto request) {
        companyAccess.requireAdmin(session);
        StoreDetails details = validDetails(request);
        checkMapShop(details);
        return transactionTemplate.execute(status -> addStore(session, details, request.managerId()));
    }

    private StoreDto addStore(CompanySession session, StoreDetails details, Long managerId) {
        Company company = companyAccess.lockAsAdmin(session);
        checkNotAdded(company.getId(), details.shopId(), null);
        checkNotClaimed(details.shopId(), null);
        Store store = new Store(company, details, clock.instant());
        store.setManager(findManager(company.getId(), managerId));
        return save(store);
    }

    public StoreDto updateStore(CompanySession session, long storeId, SaveStoreRequestDto request) {
        long companyId = companyAccess.requireAdmin(session);
        StoreDetails details = validDetails(request);
        storeRepository.findDetails(storeId, companyId)
                .filter(saved -> !details.hasSameMapShopAs(saved))
                .ifPresent(saved -> checkMapShop(details));
        return transactionTemplate.execute(status -> updateStore(session, storeId, details, request));
    }

    private StoreDto updateStore(CompanySession session, long storeId, StoreDetails details, SaveStoreRequestDto request) {
        long companyId = companyAccess.lockAsAdmin(session).getId();
        Store store = findStore(companyId, storeId, request.version());
        store.setManager(findManager(companyId, request.managerId()));
        if (details.equals(store.getDetails())) {
            return save(store);
        }
        checkNotAdded(companyId, details.shopId(), storeId);
        if (store.isPublic()) {
            checkNotClaimed(details.shopId(), storeId);
        }
        store.change(details, clock.instant());
        StoreDto saved = save(store);
        if (store.isPublic()) {
            itemRepository.updateTargetStore(store);
        }
        return saved;
    }

    @Transactional
    public void deleteStore(CompanySession session, long storeId, Integer version) {
        Store store = findStore(companyAccess.lockAsAdmin(session).getId(), storeId, version);
        if (store.getStatus() == StoreStatus.DISABLED) {
            throw new ApiException(ErrorCode.STORE_DISABLED);
        }
        itemRepository.clearTargetShops(List.of(store.getOwnId()));
        storeRepository.delete(store);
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

    private CompanyAccount findManager(long companyId, Long managerId) {
        return managerId == null ? null : accountRepository.findManager(managerId, companyId)
                .orElseThrow(() -> new ApiException(ErrorCode.MANAGER_NOT_FOUND));
    }

    private void checkMapShop(StoreDetails details) {
        if (details.shopId() != null
                && !mapShopFinder.isNear(details.shopId(), details.latitude(), details.longitude())) {
            throw new ApiException(ErrorCode.MAP_SHOP_NOT_NEARBY);
        }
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

    private void checkNotClaimed(String shopId, Long ownStoreId) {
        if (shopId == null) {
            return;
        }
        storeRepository.findByActiveShopId(shopId)
                .filter(found -> !found.getId().equals(ownStoreId))
                .ifPresent(found -> {
                    throw new ApiException(ErrorCode.STORE_ALREADY_CLAIMED);
                });
    }

    private StoreDto save(Store store) {
        try {
            return StoreDto.from(storeRepository.saveAndFlush(store));
        } catch (DataIntegrityViolationException e) {
            if (UniqueKeys.isViolated(e, UniqueKeys.COMPANY_SHOP)) {
                throw new ApiException(ErrorCode.STORE_ALREADY_ADDED);
            }
            if (UniqueKeys.isViolated(e, UniqueKeys.ACTIVE_SHOP)) {
                throw new ApiException(ErrorCode.STORE_ALREADY_CLAIMED);
            }
            throw e;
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
