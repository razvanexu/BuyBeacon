package com.buybeacon.backend.controller;

import com.buybeacon.backend.dto.ShopNameRequest;
import com.buybeacon.backend.dto.ShopNameResult;
import com.buybeacon.backend.service.ShopNameSearch;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class ShopNameController {
    private final ShopNameSearch search;

    public ShopNameController(ShopNameSearch search) {
        this.search = search;
    }

    @PostMapping("/api/shops/search")
    public ShopNameResult find(@RequestBody ShopNameRequest request) {
        return search.find(request);
    }
}
