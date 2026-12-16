package com.buybeacon.backend.service;

import com.buybeacon.backend.dto.StoreChainDto;
import com.buybeacon.backend.entity.StoreChain;
import com.buybeacon.backend.exception.ApiException;
import com.buybeacon.backend.exception.ErrorCode;
import com.buybeacon.backend.repository.StoreChainRepository;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

@Service
public class StoreChainServiceImp implements StoreChainService {

    static final int MAX_SHOPS_PER_CHAIN = 20;

    private final StoreChainRepository storeChainRepository;
    private final PhysicalStoreDiscoveryService physicalStoreDiscoveryService;

    public StoreChainServiceImp(StoreChainRepository storeChainRepository,
                                PhysicalStoreDiscoveryService physicalStoreDiscoveryService) {
        this.storeChainRepository = storeChainRepository;
        this.physicalStoreDiscoveryService = physicalStoreDiscoveryService;
    }

    @Override
    public List<StoreChainDto> getChains() {
        return storeChainRepository.findAll().stream()
                .sorted(Comparator.comparing((StoreChain chain) -> ProductNames.normalize(chain.getName())))
                .map(StoreChainDto::from)
                .toList();
    }

    @Override
    public StoreChain getChain(String chainId) {
        return storeChainRepository.findById(chainId)
                .orElseThrow(() -> new ApiException(ErrorCode.CHAIN_NOT_FOUND));
    }

    @Override
    public List<ChainShop> findShops(List<String> chainIds, Double latitude, Double longitude) {
        if (chainIds.isEmpty() || latitude == null || longitude == null) {
            return List.of();
        }
        List<StoreChain> chains = storeChainRepository.findAll();
        StoreChainMatcher matcher = new StoreChainMatcher(chains);
        Set<String> wantedIds = new HashSet<>(chainIds);
        Map<List<String>, Set<String>> wantedIdsByTags = chains.stream()
                .filter(chain -> wantedIds.contains(chain.getId()))
                .collect(Collectors.groupingBy(StoreChain::getOsmTags, LinkedHashMap::new,
                        Collectors.mapping(StoreChain::getId, Collectors.toSet())));

        List<ChainShop> shops = new ArrayList<>();
        wantedIdsByTags.forEach((osmTags, ids) ->
                shops.addAll(findShops(osmTags, ids, matcher, latitude, longitude)));
        return shops;
    }

    private List<ChainShop> findShops(List<String> osmTags, Set<String> chainIds, StoreChainMatcher matcher,
                                      double latitude, double longitude) {
        Map<String, Integer> shopsPerChain = new LinkedHashMap<>();
        List<ChainShop> shops = new ArrayList<>();
        for (PhysicalStoreCandidate store
                : physicalStoreDiscoveryService.findAllNearby(osmTags, latitude, longitude)) {
            matcher.findChainId(store)
                    .filter(chainIds::contains)
                    .filter(chainId -> shopsPerChain.merge(chainId, 1, Integer::sum) <= MAX_SHOPS_PER_CHAIN)
                    .map(chainId -> new ChainShop(chainId, new DiscoveredShop(
                            store.name(), store.latitude(), store.longitude(), store.sourceId())))
                    .ifPresent(shops::add);
        }
        return shops;
    }
}
