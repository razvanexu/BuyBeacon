package com.buybeacon.backend.dto;

public record AccountCodeRequestDto(String email, String code, String newPassword) {
}
