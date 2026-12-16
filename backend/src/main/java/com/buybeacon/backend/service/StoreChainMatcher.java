package com.buybeacon.backend.service;

import com.buybeacon.backend.entity.StoreChain;

import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.regex.Pattern;

class StoreChainMatcher {

    private static final Pattern SEPARATORS = Pattern.compile("[^a-z0-9]+");

    private final List<NameStart> longestFirst;

    StoreChainMatcher(List<StoreChain> chains) {
        this.longestFirst = chains.stream()
                .flatMap(chain -> chain.getNameStarts().stream().map(text -> new NameStart(text, chain)))
                .sorted(Comparator.comparingInt((NameStart start) -> start.text().length()).reversed())
                .toList();
    }

    Optional<String> findChainId(PhysicalStoreCandidate store) {
        String name = words(store.name());
        return longestFirst.stream()
                .filter(start -> name.equals(start.text()) || name.startsWith(start.text() + " "))
                .findFirst()
                .map(NameStart::chain)
                .filter(chain -> chain.getOsmTags().contains("shop=" + store.storeType()))
                .map(StoreChain::getId);
    }

    private String words(String name) {
        return SEPARATORS.matcher(ProductNames.normalize(name)).replaceAll(" ").trim();
    }

    private record NameStart(String text, StoreChain chain) {
    }
}
