package com.buybeacon.backend.repository;

import com.buybeacon.backend.entity.User;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

public interface UserRepository extends JpaRepository<User, Long> {

    Optional<User> findByEmail(String email);

    boolean existsByEmail(String email);

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("""
            UPDATE User u SET u.passwordHash = :passwordHash, u.tokenVersion = u.tokenVersion + 1
            WHERE u.id = :id AND u.tokenVersion = :expectedTokenVersion
            """)
    int updatePassword(@Param("id") long id,
                       @Param("expectedTokenVersion") int expectedTokenVersion,
                       @Param("passwordHash") String passwordHash);
}
