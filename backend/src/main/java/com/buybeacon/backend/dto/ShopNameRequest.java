package com.buybeacon.backend.dto;

public record ShopNameRequest(String name, String city, Double latitude, Double longitude,
                              Double south, Double west, Double north, Double east) {}
