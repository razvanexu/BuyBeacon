package com.buybeacon.backend.service;

import com.buybeacon.backend.dto.StoreChainDto;
import com.buybeacon.backend.entity.StoreChain;

import java.util.List;

public interface StoreChainService {

    List<StoreChainDto> getChains();

    StoreChain getChain(String chainId);

    List<ChainShop> findShops(List<String> chainIds, Double latitude, Double longitude);
}
