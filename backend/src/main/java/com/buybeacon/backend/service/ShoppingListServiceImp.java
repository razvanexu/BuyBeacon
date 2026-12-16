package com.buybeacon.backend.service;

import com.buybeacon.backend.dto.ShoppingListItemDto;
import com.buybeacon.backend.entity.ShoppingListItem;
import com.buybeacon.backend.entity.TargetShop;
import com.buybeacon.backend.exception.ApiException;
import com.buybeacon.backend.exception.ErrorCode;
import com.buybeacon.backend.repository.ShoppingListItemRepository;
import com.buybeacon.backend.repository.UserRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Clock;
import java.util.List;

@Service
public class ShoppingListServiceImp implements ShoppingListService {

    private static final int MAX_NAME_LENGTH = 255;

    private final ShoppingListItemRepository itemRepository;
    private final UserRepository userRepository;
    private final ProductLimitService productLimitService;
    private final TargetShopFinder targetShopFinder;
    private final StoreChainService storeChainService;
    private final TransactionTemplate transactionTemplate;
    private final Clock clock;

    public ShoppingListServiceImp(ShoppingListItemRepository itemRepository,
                                  UserRepository userRepository,
                                  ProductLimitService productLimitService,
                                  TargetShopFinder targetShopFinder,
                                  StoreChainService storeChainService,
                                  TransactionTemplate transactionTemplate,
                                  Clock clock) {
        this.itemRepository = itemRepository;
        this.userRepository = userRepository;
        this.productLimitService = productLimitService;
        this.targetShopFinder = targetShopFinder;
        this.storeChainService = storeChainService;
        this.transactionTemplate = transactionTemplate;
        this.clock = clock;
    }

    @Override
    @Transactional(readOnly = true)
    public List<ShoppingListItemDto> getItems(long userId) {
        return itemRepository.findByUserIdOrderById(userId).stream().map(ShoppingListItemDto::from).toList();
    }

    @Override
    @Transactional
    public ShoppingListItemDto addItem(long userId, String name) {
        String cleanName = validName(name);
        String normalizedName = ProductNames.normalize(cleanName);
        lockList(userId);
        if (itemRepository.findByUserIdAndNormalizedName(userId, normalizedName).isPresent()) {
            throw new ApiException(ErrorCode.PRODUCT_ALREADY_IN_LIST);
        }
        productLimitService.checkLimit(itemRepository.countByUserId(userId) + 1, true);

        ShoppingListItem item = new ShoppingListItem(userId, cleanName, normalizedName, clock.instant());
        return ShoppingListItemDto.from(itemRepository.save(item));
    }

    @Override
    @Transactional
    public ShoppingListItemDto updateItem(long userId, long itemId, String name, Boolean resolved) {
        if (name == null && resolved == null) {
            throw new ApiException(ErrorCode.MALFORMED_REQUEST);
        }
        String cleanName = name == null ? null : validName(name);
        lockList(userId);
        ShoppingListItem item = findItem(userId, itemId);
        if (cleanName != null) {
            rename(item, cleanName);
        }
        if (resolved != null) {
            item.setResolved(resolved);
        }
        return ShoppingListItemDto.from(itemRepository.save(item));
    }

    @Override
    public ShoppingListItemDto setTargetShop(long userId, long itemId, String shopId) {
        if (shopId == null || shopId.isBlank()) {
            throw new ApiException(ErrorCode.MALFORMED_REQUEST);
        }
        if (!itemRepository.existsByIdAndUserId(itemId, userId)) {
            throw new ApiException(ErrorCode.PRODUCT_NOT_FOUND);
        }
        boolean alreadyChosen = itemRepository.existsByIdAndUserIdAndTargetShopShopId(itemId, userId, shopId);
        TargetShop newShop = alreadyChosen ? null : targetShopFinder.find(shopId);
        return transactionTemplate.execute(status -> {
            lockList(userId);
            ShoppingListItem item = findItem(userId, itemId);
            if (newShop != null) {
                item.setTargetShop(newShop);
            }
            return ShoppingListItemDto.from(itemRepository.save(item));
        });
    }

    @Override
    @Transactional
    public ShoppingListItemDto clearTargetShop(long userId, long itemId) {
        lockList(userId);
        ShoppingListItem item = findItem(userId, itemId);
        item.setTargetShop(null);
        return ShoppingListItemDto.from(itemRepository.save(item));
    }

    @Override
    @Transactional
    public ShoppingListItemDto setTargetChain(long userId, long itemId, String chainId) {
        if (chainId == null || chainId.isBlank()) {
            throw new ApiException(ErrorCode.MALFORMED_REQUEST);
        }
        lockList(userId);
        ShoppingListItem item = findItem(userId, itemId);
        item.setTargetChain(storeChainService.getChain(chainId));
        return ShoppingListItemDto.from(itemRepository.save(item));
    }

    @Override
    @Transactional
    public ShoppingListItemDto clearTargetChain(long userId, long itemId) {
        lockList(userId);
        ShoppingListItem item = findItem(userId, itemId);
        item.setTargetChain(null);
        return ShoppingListItemDto.from(itemRepository.save(item));
    }

    @Override
    @Transactional
    public void deleteItem(long userId, long itemId) {
        lockList(userId);
        if (itemRepository.deleteByIdAndUserId(itemId, userId) == 0) {
            throw new ApiException(ErrorCode.PRODUCT_NOT_FOUND);
        }
    }

    private ShoppingListItem findItem(long userId, long itemId) {
        return itemRepository.findByIdAndUserId(itemId, userId)
                .orElseThrow(() -> new ApiException(ErrorCode.PRODUCT_NOT_FOUND));
    }

    private void rename(ShoppingListItem item, String cleanName) {
        String normalizedName = ProductNames.normalize(cleanName);
        boolean usedByAnotherItem = itemRepository.findByUserIdAndNormalizedName(item.getUserId(), normalizedName)
                .filter(found -> !found.getId().equals(item.getId()))
                .isPresent();
        if (usedByAnotherItem) {
            throw new ApiException(ErrorCode.PRODUCT_ALREADY_IN_LIST);
        }
        item.rename(cleanName, normalizedName);
    }

    private void lockList(long userId) {
        userRepository.findByIdForUpdate(userId).orElseThrow(() -> new ApiException(ErrorCode.LOGIN_REQUIRED));
    }

    private String validName(String name) {
        String cleanName = name == null ? "" : ProductNames.clean(name);
        String normalizedName = ProductNames.normalize(cleanName);
        if (normalizedName.isEmpty()) {
            throw new ApiException(ErrorCode.PRODUCT_NAME_REQUIRED);
        }
        if (cleanName.length() > MAX_NAME_LENGTH || normalizedName.length() > MAX_NAME_LENGTH) {
            throw new ApiException(ErrorCode.PRODUCT_NAME_TOO_LONG);
        }
        return cleanName;
    }
}
