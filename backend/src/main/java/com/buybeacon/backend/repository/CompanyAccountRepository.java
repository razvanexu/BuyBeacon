package com.buybeacon.backend.repository;

import com.buybeacon.backend.entity.CompanyAccount;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface CompanyAccountRepository extends JpaRepository<CompanyAccount, Long> {

    @EntityGraph(attributePaths = "company")
    List<CompanyAccount> findAllByOrderByCompanyId();

    Optional<CompanyAccount> findByEmail(String email);

    Optional<CompanyAccount> findByCompanyId(long companyId);

    boolean existsByEmail(String email);

    @Query("SELECT a.company.id FROM CompanyAccount a WHERE a.id = :accountId")
    Optional<Long> findCompanyId(@Param("accountId") long accountId);

    @Query("SELECT a.tokenVersion FROM CompanyAccount a WHERE a.id = :accountId")
    Optional<Integer> findTokenVersion(@Param("accountId") long accountId);
}
