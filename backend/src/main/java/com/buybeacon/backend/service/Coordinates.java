package com.buybeacon.backend.service;

import com.buybeacon.backend.exception.ApiException;
import com.buybeacon.backend.exception.ErrorCode;

final class Coordinates {

    private static final int MAX_LATITUDE = 90;
    private static final int MAX_LONGITUDE = 180;

    private Coordinates() {
    }

    static void requireValid(Double latitude, Double longitude) {
        if (!isValid(latitude, MAX_LATITUDE) || !isValid(longitude, MAX_LONGITUDE)) {
            throw new ApiException(ErrorCode.MALFORMED_REQUEST);
        }
    }

    private static boolean isValid(Double value, int limit) {
        return value != null && Math.abs(value) <= limit;
    }
}
