package com.buybeacon.backend.dto;

import java.util.List;

public record ShopNameResult(double latitude, double longitude, int radiusMeters, List<ShopResponseDto> shops) {}
