package com.buybeacon.backend.dto;

import com.buybeacon.backend.entity.CompanyAccount;

public record StoreManagerDto(Long id, String name) {

    public static StoreManagerDto from(CompanyAccount manager) {
        return manager == null ? null : new StoreManagerDto(manager.getId(), manager.getName());
    }
}
