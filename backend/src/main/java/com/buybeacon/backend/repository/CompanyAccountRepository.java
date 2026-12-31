package com.buybeacon.backend.repository;

import com.buybeacon.backend.entity.CompanyAccount;
import com.buybeacon.backend.model.CompanyAccountState;
import com.buybeacon.backend.model.CompanyRole;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface CompanyAccountRepository extends JpaRepository<CompanyAccount, Long> {

    @EntityGraph(attributePaths = "company")
    List<CompanyAccount> findByRoleOrderByCompanyId(CompanyRole role);

    List<CompanyAccount> findByCompanyId(long companyId);

    List<CompanyAccount> findByCompanyIdAndRoleOrderByNameAscIdAsc(long companyId, CompanyRole role);

    Optional<CompanyAccount> findFirstByCompanyIdAndRoleOrderById(long companyId, CompanyRole role);

    Optional<CompanyAccount> findByIdAndCompanyIdAndRole(long id, long companyId, CompanyRole role);

    Optional<CompanyAccount> findByEmail(String email);

    boolean existsByEmail(String email);

    @Query("SELECT a.company.id FROM CompanyAccount a WHERE a.email = :email")
    Optional<Long> findCompanyId(@Param("email") String email);

    @Query("""
            SELECT new com.buybeacon.backend.model.CompanyAccountState(a.company.id, a.role, a.enabled, a.tokenVersion)
            FROM CompanyAccount a WHERE a.id = :accountId""")
    Optional<CompanyAccountState> findState(@Param("accountId") long accountId);

    default Optional<CompanyAccount> findAdmin(long companyId) {
        return findFirstByCompanyIdAndRoleOrderById(companyId, CompanyRole.ADMIN);
    }

    default Optional<CompanyAccount> findManager(long id, long companyId) {
        return findByIdAndCompanyIdAndRole(id, companyId, CompanyRole.MANAGER);
    }
}
