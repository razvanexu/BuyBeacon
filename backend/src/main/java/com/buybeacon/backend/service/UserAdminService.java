package com.buybeacon.backend.service;

import com.buybeacon.backend.dto.UserAccountDto;
import com.buybeacon.backend.model.UserRole;

import java.util.List;

public interface UserAdminService {

    List<UserAccountDto> getUsers();

    UserAccountDto updateUser(long adminId, long userId, UserRole role, Boolean enabled);
}
