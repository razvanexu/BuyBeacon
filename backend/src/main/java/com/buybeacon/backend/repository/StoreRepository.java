package com.buybeacon.backend.repository;

import com.buybeacon.backend.entity.Store;
import com.buybeacon.backend.model.StoreStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface StoreRepository extends JpaRepository<Store, Long> {

    @EntityGraph(attributePaths = "company")
    List<Store> findAllByOrderById();

    @EntityGraph(attributePaths = "company")
    List<Store> findByStatusOrderById(StoreStatus status);

    List<Store> findByCompanyIdOrderById(long companyId);

    int countByCompanyId(long companyId);

    Optional<Store> findByCompanyIdAndShopId(long companyId, String shopId);

    Optional<Store> findByApprovedShopId(String shopId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT s FROM Store s WHERE s.id = :id")
    Optional<Store> findByIdForUpdate(@Param("id") long id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT s FROM Store s WHERE s.id = :id AND s.company.id = :companyId")
    Optional<Store> findByIdAndCompanyIdForUpdate(@Param("id") long id, @Param("companyId") long companyId);
}
