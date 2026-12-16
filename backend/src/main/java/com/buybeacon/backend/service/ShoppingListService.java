package com.buybeacon.backend.service;

import com.buybeacon.backend.dto.ShoppingListItemDto;

import java.util.List;

public interface ShoppingListService {

    List<ShoppingListItemDto> getItems(long userId);

    ShoppingListItemDto addItem(long userId, String name);

    ShoppingListItemDto updateItem(long userId, long itemId, String name, Boolean resolved);

    ShoppingListItemDto setTargetShop(long userId, long itemId, String shopId);

    ShoppingListItemDto clearTargetShop(long userId, long itemId);

    ShoppingListItemDto setTargetChain(long userId, long itemId, String chainId);

    ShoppingListItemDto clearTargetChain(long userId, long itemId);

    void deleteItem(long userId, long itemId);
}
