package com.example.mini_wallet_hexagonalddd.infrastructure.persistence;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.time.LocalDateTime;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.example.mini_wallet_hexagonalddd.domain.exception.InvalidAmountException;
import com.example.mini_wallet_hexagonalddd.domain.model.Wallet;
import com.example.mini_wallet_hexagonalddd.domain.model.WalletStatus;
import com.example.mini_wallet_hexagonalddd.infrastructure.persistence.entity.WalletJpaEntity;

/**
 * Entity ⇄ Domain 雙向轉換測試：純單元測試，不需要資料庫。
 */
@DisplayName("Entity ⇄ Domain 轉換")
class WalletPersistenceMapperTest {

    private static final String WALLET_ID = "W001";
    private static final String TWD = "TWD";

    @Test
    @DisplayName("聚合根 → Entity：狀態列舉被攤平成字串")
    void toEntity() {
        LocalDateTime updatedAt = LocalDateTime.now().minusHours(1);
        Wallet wallet = Wallet.restore(WALLET_ID, TWD, new BigDecimal("1234.56"),
                WalletStatus.FROZEN, updatedAt);

        WalletJpaEntity entity = WalletPersistenceMapper.toEntity(wallet);

        assertThat(entity.getWalletId()).isEqualTo(WALLET_ID);
        assertThat(entity.getCurrency()).isEqualTo(TWD);
        assertThat(entity.getBalance()).isEqualByComparingTo("1234.56");
        assertThat(entity.getStatus()).isEqualTo("FROZEN");
        assertThat(entity.getUpdatedAt()).isEqualTo(updatedAt);
    }

    @Test
    @DisplayName("Entity → 聚合根：字串還原成狀態列舉")
    void toDomain() {
        LocalDateTime updatedAt = LocalDateTime.now().minusHours(2);
        WalletJpaEntity entity = new WalletJpaEntity(WALLET_ID, TWD, new BigDecimal("900.00"),
                "ACTIVE", updatedAt);

        Wallet wallet = WalletPersistenceMapper.toDomain(entity);

        assertThat(wallet.id()).isEqualTo(WALLET_ID);
        assertThat(wallet.balance().currency()).isEqualTo(TWD);
        assertThat(wallet.balance().amount()).isEqualByComparingTo("900.00");
        assertThat(wallet.status()).isEqualTo(WalletStatus.ACTIVE);
        assertThat(wallet.updatedAt()).isEqualTo(updatedAt);
    }

    @Test
    @DisplayName("來回轉換不失真")
    void 來回轉換() {
        LocalDateTime updatedAt = LocalDateTime.now().minusMinutes(5);
        Wallet original = Wallet.restore(WALLET_ID, TWD, new BigDecimal("0.01"),
                WalletStatus.ACTIVE, updatedAt);

        Wallet roundTrip = WalletPersistenceMapper.toDomain(WalletPersistenceMapper.toEntity(original));

        assertThat(roundTrip.id()).isEqualTo(original.id());
        assertThat(roundTrip.balance().amount()).isEqualByComparingTo(original.balance().amount());
        assertThat(roundTrip.balance().currency()).isEqualTo(original.balance().currency());
        assertThat(roundTrip.status()).isEqualTo(original.status());
        assertThat(roundTrip.updatedAt()).isEqualTo(original.updatedAt());
    }

    @Test
    @DisplayName("還原時仍套用不變量：資料表餘額被改成負數就組不出聚合")
    void 還原時檢核不變量() {
        WalletJpaEntity corrupted = new WalletJpaEntity(WALLET_ID, TWD, new BigDecimal("-1.00"),
                "ACTIVE", LocalDateTime.now());

        assertThatThrownBy(() -> WalletPersistenceMapper.toDomain(corrupted))
                .isInstanceOf(InvalidAmountException.class);
    }
}
