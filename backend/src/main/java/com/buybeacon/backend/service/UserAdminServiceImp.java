package com.buybeacon.backend.service;

import com.buybeacon.backend.dto.UserAccountDto;
import com.buybeacon.backend.entity.User;
import com.buybeacon.backend.exception.ApiException;
import com.buybeacon.backend.exception.ErrorCode;
import com.buybeacon.backend.model.UserRole;
import com.buybeacon.backend.repository.UserRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;

@Service
public class UserAdminServiceImp implements UserAdminService {

    private static final Logger logger = LoggerFactory.getLogger(UserAdminServiceImp.class);

    private final UserRepository userRepository;

    public UserAdminServiceImp(UserRepository userRepository) {
        this.userRepository = userRepository;
    }

    @Override
    @Transactional(readOnly = true)
    public List<UserAccountDto> getUsers() {
        return userRepository.findAllByOrderById().stream().map(UserAccountDto::from).toList();
    }

    @Override
    @Transactional
    public UserAccountDto updateUser(long adminId, long userId, UserRole role, Boolean enabled) {
        if (role == null && enabled == null) {
            throw new ApiException(ErrorCode.MALFORMED_REQUEST);
        }
        if (adminId == userId) {
            throw new ApiException(ErrorCode.CANNOT_CHANGE_OWN_ACCOUNT);
        }
        List<User> locked = userRepository.findAllByIdForUpdate(List.of(adminId, userId));
        find(locked, adminId)
                .filter(admin -> admin.isEnabled() && admin.getRole() == UserRole.ADMIN)
                .orElseThrow(() -> new ApiException(ErrorCode.ACCESS_DENIED));
        User user = find(locked, userId).orElseThrow(() -> new ApiException(ErrorCode.USER_NOT_FOUND));

        if (role != null) {
            user.setRole(role);
        }
        if (enabled != null) {
            if (user.isEnabled() && !enabled) {
                user.revokeTokens();
            }
            user.setEnabled(enabled);
        }
        logger.info("Admin {} updated account {}: role {}, enabled {}",
                adminId, userId, user.getRole(), user.isEnabled());
        return UserAccountDto.from(userRepository.save(user));
    }

    private Optional<User> find(List<User> users, long id) {
        return users.stream().filter(user -> user.getId() == id).findFirst();
    }
}
