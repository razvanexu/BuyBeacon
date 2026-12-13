package com.buybeacon.backend.service;

import com.buybeacon.backend.dto.AuthResponseDto;

public interface AuthService {

    AuthResponseDto register(String email, String password);

    AuthResponseDto login(String email, String password, String clientIp);

    AuthResponseDto changePassword(long userId, String currentPassword, String newPassword, String clientIp);
}
