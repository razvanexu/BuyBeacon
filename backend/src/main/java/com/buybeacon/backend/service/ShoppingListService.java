package com.buybeacon.backend.service;

import com.buybeacon.backend.dto.ShoppingListItemDto;

import java.util.List;

public interface ShoppingListService {

    List<ShoppingListItemDto> getItems(long userId);

    ShoppingListItemDto addItem(long userId, String name);

    ShoppingListItemDto updateItem(long userId, long itemId, String name, Boolean resolved);

    void deleteItem(long userId, long itemId);
}
