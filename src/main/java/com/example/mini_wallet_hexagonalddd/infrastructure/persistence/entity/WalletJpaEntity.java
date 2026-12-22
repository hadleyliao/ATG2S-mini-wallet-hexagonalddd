package com.example.mini_wallet_hexagonalddd.infrastructure.persistence.entity;

import java.math.BigDecimal;
import java.time.LocalDateTime;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/**
 * JPA Entity：對應 MSSQL 資料表 {@code dbo.wallets}。
 * <p><b>它只是持久化載體，不是領域模型</b>：沒有任何業務方法、沒有不變量檢核，
 * 也刻意<b>不提供 setter</b>——每次存檔都由 Mapper 建立一個新實例，
 * 避免有人把它當成可以隨手改動的「錢包」。
 * <p>對照三層式 MVC：MVC 版的 {@code WalletEntity} 除了欄位還掛了
 * {@code @PrePersist / @PreUpdate} 自動更新 {@code updatedAt}——等於把「異動要更新時間戳記」
 * 這條業務規則放進持久層。本版的 {@code updatedAt} 由聚合根 {@code Wallet} 自己維護，
 * Entity 只負責把它寫進資料表。
 */
@Entity
@Table(name = "wallets", schema = "dbo")
public class WalletJpaEntity {

    @Id
    @Column(name = "wallet_id", length = 64, nullable = false)
    private String walletId;

    @Column(name = "currency", length = 10, nullable = false)
    private String currency;

    @Column(name = "balance", precision = 19, scale = 2, nullable = false)
    private BigDecimal balance;

    @Column(name = "status", length = 20, nullable = false)
    private String status;

    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt;

    /** JPA 專用，請勿直接呼叫。 */
    protected WalletJpaEntity() {
    }

    public WalletJpaEntity(String walletId,
                           String currency,
                           BigDecimal balance,
                           String status,
                           LocalDateTime updatedAt) {
        this.walletId = walletId;
        this.currency = currency;
        this.balance = balance;
        this.status = status;
        this.updatedAt = updatedAt;
    }

    public String getWalletId() {
        return walletId;
    }

    public String getCurrency() {
        return currency;
    }

    public BigDecimal getBalance() {
        return balance;
    }

    public String getStatus() {
        return status;
    }

    public LocalDateTime getUpdatedAt() {
        return updatedAt;
    }
}
