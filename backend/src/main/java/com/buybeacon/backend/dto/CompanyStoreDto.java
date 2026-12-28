package com.buybeacon.backend.dto;

import com.buybeacon.backend.entity.Store;

public record CompanyStoreDto(
        Long companyId,
        String companyName,
        boolean companyEnabled,
        StoreDto store) {

    public static CompanyStoreDto from(Store store) {
        return new CompanyStoreDto(store.getCompany().getId(), store.getCompany().getName(),
                store.getCompany().isEnabled(), StoreDto.from(store));
    }
}
