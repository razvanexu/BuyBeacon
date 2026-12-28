package com.buybeacon.backend.dto;

public record ProductCategoryDisputeDto(String product, int categories, long votes, String fixedCategoryId) {
    public record Vote(long userId, String categoryId) {}
}
