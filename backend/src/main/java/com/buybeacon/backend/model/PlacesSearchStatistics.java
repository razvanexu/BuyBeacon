package com.buybeacon.backend.model;

public record PlacesSearchStatistics(
        boolean placesNeeded,
        int typeCalls,
        int keywordCalls,
        int typeNewShops,
        int keywordNewShops,
        int blockedCalls,
        int errors,
        long placesDurationMs
) {

    public static PlacesSearchStatistics osmOnly() {
        return new PlacesSearchStatistics(false, 0, 0, 0, 0, 0, 0, 0);
    }
}
