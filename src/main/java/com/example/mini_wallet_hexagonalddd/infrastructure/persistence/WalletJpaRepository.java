package com.example.mini_wallet_hexagonalddd.infrastructure.persistence;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.example.mini_wallet_hexagonalddd.infrastructure.persistence.entity.WalletJpaEntity;

import jakarta.persistence.LockModeType;

/**
 * Spring Data JPA Repository：純技術細節，只有 infrastructure 看得到。
 * <p>核心（domain / application）認得的是 {@code WalletRepositoryPort} 介面，不是本介面。
 */
public interface WalletJpaRepository extends JpaRepository<WalletJpaEntity, String> {

    /**
     * 以悲觀寫鎖讀取錢包，鎖持有到當前交易結束為止。
     * <p>這是 {@code design.md} §6 併發策略的實作落點：同一錢包的扣款／入帳／凍結
     * 會被資料庫序列化，避免兩筆併發異動讀到同一份餘額而發生遺失更新（AC-02.8）。
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select w from WalletJpaEntity w where w.walletId = :walletId")
    Optional<WalletJpaEntity> findByIdForUpdate(@Param("walletId") String walletId);
}
