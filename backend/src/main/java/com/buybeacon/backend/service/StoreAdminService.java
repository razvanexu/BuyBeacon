package com.buybeacon.backend.service;

import com.buybeacon.backend.dto.CompanyStoreDto;
import com.buybeacon.backend.entity.Company;
import com.buybeacon.backend.entity.Store;
import com.buybeacon.backend.exception.ApiException;
import com.buybeacon.backend.exception.ErrorCode;
import com.buybeacon.backend.model.StoreStatus;
import com.buybeacon.backend.repository.ShoppingListItemRepository;
import com.buybeacon.backend.repository.StoreRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.util.List;

@Service
public class StoreAdminService {

    private static final Logger logger = LoggerFactory.getLogger(StoreAdminService.class);
    private static final int MAX_REASON_LENGTH = 500;

    private final StoreRepository storeRepository;
    private final ShoppingListItemRepository itemRepository;
    private final Clock clock;

    public StoreAdminService(StoreRepository storeRepository, ShoppingListItemRepository itemRepository, Clock clock) {
        this.storeRepository = storeRepository;
        this.itemRepository = itemRepository;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public List<CompanyStoreDto> getStores(StoreStatus status) {
        List<Store> stores = status == null
                ? storeRepository.findAllByOrderById()
                : storeRepository.findByStatusOrderById(status);
        return stores.stream().map(CompanyStoreDto::from).toList();
    }

    @Transactional
    public CompanyStoreDto reviewStore(long adminId, long storeId, StoreStatus status, String reason,
                                       Integer version) {
        if (status == null || status == StoreStatus.PENDING || version == null) {
            throw new ApiException(ErrorCode.MALFORMED_REQUEST);
        }
        String cleanReason = status == StoreStatus.REJECTED ? validReason(reason) : null;
        Store store = storeRepository.findByIdForUpdate(storeId)
                .orElseThrow(() -> new ApiException(ErrorCode.STORE_NOT_FOUND));
        if (store.getVersion() != version) {
            throw new ApiException(ErrorCode.STORE_CHANGED);
        }
        if (status == StoreStatus.APPROVED) {
            approve(store);
        } else {
            store.reject(cleanReason, clock.instant());
            storeRepository.saveAndFlush(store);
            itemRepository.clearTargetShops(List.of(store.getOwnId()));
        }
        logger.info("Admin {} set store {} to {}", adminId, storeId, status);
        return CompanyStoreDto.from(store);
    }

    private void approve(Store store) {
        if (store.getShopId() != null) {
            storeRepository.findByApprovedShopId(store.getShopId())
                    .filter(found -> !found.getId().equals(store.getId()))
                    .ifPresent(found -> {
                        throw alreadyClaimed(found.getCompany());
                    });
        }
        store.approve(clock.instant());
        try {
            storeRepository.saveAndFlush(store);
        } catch (DataIntegrityViolationException e) {
            if (!UniqueKeys.isViolated(e, UniqueKeys.APPROVED_SHOP)) {
                throw e;
            }
            throw new ApiException(ErrorCode.STORE_ALREADY_CLAIMED);
        }
        if (store.isPublic()) {
            itemRepository.updateTargetStore(store);
        }
    }

    private ApiException alreadyClaimed(Company holder) {
        return new ApiException(ErrorCode.STORE_ALREADY_CLAIMED,
                "This shop is already approved for " + holder.getName() + (holder.isEnabled() ? "" : " (disabled)")
                        + ". Reject that store first.");
    }

    private String validReason(String reason) {
        return TextInput.multiLine(reason, MAX_REASON_LENGTH).orElseThrow(() -> new ApiException(
                ErrorCode.INVALID_STORE, "A rejection needs a reason of 1 to " + MAX_REASON_LENGTH + " characters."));
    }
}
