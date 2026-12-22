package com.example.mini_wallet_hexagonalddd.domain.model;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.time.LocalDateTime;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import com.example.mini_wallet_hexagonalddd.domain.exception.CurrencyMismatchException;
import com.example.mini_wallet_hexagonalddd.domain.exception.InsufficientBalanceException;
import com.example.mini_wallet_hexagonalddd.domain.exception.InvalidAmountException;
import com.example.mini_wallet_hexagonalddd.domain.exception.InvalidWalletIdException;
import com.example.mini_wallet_hexagonalddd.domain.exception.WalletAlreadyFrozenException;
import com.example.mini_wallet_hexagonalddd.domain.exception.WalletFrozenException;

/**
 * Wallet 聚合根單元測試：純 JUnit 5，零框架依賴、不需要資料庫。
 * <p>每個測試的 DisplayName 都標註對應的驗收標準編號（見 specs/requirements.md）。
 */
@DisplayName("Wallet 聚合根")
class WalletTest {

    private static final String WALLET_ID = "W001";
    private static final String TWD = "TWD";

    /** 建立一個餘額 1000 TWD 的 ACTIVE 錢包，更新時間刻意設為昨天以便驗證時間戳記有被更新。 */
    private static Wallet activeWalletWith1000() {
        return Wallet.restore(WALLET_ID, TWD, new BigDecimal("1000.00"),
                WalletStatus.ACTIVE, LocalDateTime.now().minusDays(1));
    }

    /** 建立一個餘額 1000 TWD 的 FROZEN 錢包。 */
    private static Wallet frozenWalletWith1000() {
        return Wallet.restore(WALLET_ID, TWD, new BigDecimal("1000.00"),
                WalletStatus.FROZEN, LocalDateTime.now().minusDays(1));
    }

    @Nested
    @DisplayName("建立錢包（US-01）")
    class Create {

        @Test
        @DisplayName("AC-01.1 正常建立：狀態為 ACTIVE、餘額與幣別正確、有更新時間")
        void 正常建立() {
            Wallet wallet = Wallet.create(WALLET_ID, TWD, new BigDecimal("1000"));

            assertThat(wallet.id()).isEqualTo(WALLET_ID);
            assertThat(wallet.balance().amount()).isEqualByComparingTo("1000");
            assertThat(wallet.balance().currency()).isEqualTo(TWD);
            assertThat(wallet.status()).isEqualTo(WalletStatus.ACTIVE);
            assertThat(wallet.updatedAt()).isNotNull();
        }

        @Test
        @DisplayName("AC-01.1 初始餘額為 0 可以建立")
        void 初始餘額為零() {
            Wallet wallet = Wallet.create(WALLET_ID, TWD, BigDecimal.ZERO);

            assertThat(wallet.balance().amount()).isEqualByComparingTo("0");
            assertThat(wallet.status()).isEqualTo(WalletStatus.ACTIVE);
        }

        @Test
        @DisplayName("AC-01.5 幣別自動正規化為大寫")
        void 幣別正規化() {
            Wallet wallet = Wallet.create(WALLET_ID, " twd ", new BigDecimal("1000"));

            assertThat(wallet.balance().currency()).isEqualTo(TWD);
        }

        @Test
        @DisplayName("AC-01.3 錢包編號為 null 時拒絕")
        void 編號為null() {
            assertThatThrownBy(() -> Wallet.create(null, TWD, new BigDecimal("1000")))
                    .isInstanceOf(InvalidWalletIdException.class);
        }

        @Test
        @DisplayName("AC-01.3 錢包編號為空白時拒絕")
        void 編號為空白() {
            assertThatThrownBy(() -> Wallet.create("   ", TWD, new BigDecimal("1000")))
                    .isInstanceOf(InvalidWalletIdException.class);
        }

        @Test
        @DisplayName("AC-01.3 幣別為空時拒絕")
        void 幣別為空() {
            assertThatThrownBy(() -> Wallet.create(WALLET_ID, "  ", new BigDecimal("1000")))
                    .isInstanceOf(CurrencyMismatchException.class);
        }

        @Test
        @DisplayName("AC-01.3 幣別長度超過 10 時拒絕")
        void 幣別長度超限() {
            assertThatThrownBy(() -> Wallet.create(WALLET_ID, "ABCDEFGHIJK", new BigDecimal("1000")))
                    .isInstanceOf(CurrencyMismatchException.class);
        }

        @Test
        @DisplayName("AC-01.3 初始餘額為 null 時拒絕")
        void 初始餘額為null() {
            assertThatThrownBy(() -> Wallet.create(WALLET_ID, TWD, null))
                    .isInstanceOf(InvalidAmountException.class);
        }

        @Test
        @DisplayName("AC-01.3 初始餘額為負數時拒絕")
        void 初始餘額為負() {
            assertThatThrownBy(() -> Wallet.create(WALLET_ID, TWD, new BigDecimal("-1")))
                    .isInstanceOf(InvalidAmountException.class);
        }

        @Test
        @DisplayName("AC-01.4 初始餘額小數超過 2 位時拒絕")
        void 初始餘額小數位溢位() {
            assertThatThrownBy(() -> Wallet.create(WALLET_ID, TWD, new BigDecimal("100.005")))
                    .isInstanceOf(InvalidAmountException.class);
        }
    }

    @Nested
    @DisplayName("還原錢包（供持久層 Mapper 使用）")
    class Restore {

        @Test
        @DisplayName("可還原為 FROZEN 狀態並保留原始更新時間")
        void 還原凍結錢包() {
            LocalDateTime updatedAt = LocalDateTime.now().minusDays(3);

            Wallet wallet = Wallet.restore(WALLET_ID, TWD, new BigDecimal("500.00"),
                    WalletStatus.FROZEN, updatedAt);

            assertThat(wallet.status()).isEqualTo(WalletStatus.FROZEN);
            assertThat(wallet.updatedAt()).isEqualTo(updatedAt);
        }

        @Test
        @DisplayName("套用與 create 相同的不變量：餘額為負時拒絕還原（資料表被改壞也組不出不合法聚合）")
        void 還原時仍檢核不變量() {
            LocalDateTime updatedAt = LocalDateTime.now();

            assertThatThrownBy(() -> Wallet.restore(WALLET_ID, TWD, new BigDecimal("-1"),
                    WalletStatus.ACTIVE, updatedAt))
                    .isInstanceOf(InvalidAmountException.class);
        }
    }

    @Nested
    @DisplayName("扣款（US-02）")
    class Debit {

        @Test
        @DisplayName("AC-02.1 正常扣款：餘額減少且更新時間被更新")
        void 正常扣款() {
            Wallet wallet = activeWalletWith1000();
            LocalDateTime before = wallet.updatedAt();

            wallet.debit(new BigDecimal("100.50"), TWD);

            assertThat(wallet.balance().amount()).isEqualByComparingTo("899.50");
            assertThat(wallet.updatedAt()).isAfter(before);
        }

        @Test
        @DisplayName("AC-02.1 扣到餘額剛好為 0 可以成功")
        void 扣到剛好為零() {
            Wallet wallet = activeWalletWith1000();

            wallet.debit(new BigDecimal("1000.00"), TWD);

            assertThat(wallet.balance().amount()).isEqualByComparingTo("0.00");
        }

        @Test
        @DisplayName("AC-02.3 幣別大小寫不同視為一致，可以扣款")
        void 幣別大小寫不同() {
            Wallet wallet = activeWalletWith1000();

            wallet.debit(new BigDecimal("100"), "twd");

            assertThat(wallet.balance().amount()).isEqualByComparingTo("900.00");
        }

        @Test
        @DisplayName("AC-02.2 金額為 null 時拒絕且餘額不變")
        void 金額為null() {
            Wallet wallet = activeWalletWith1000();

            assertThatThrownBy(() -> wallet.debit(null, TWD))
                    .isInstanceOf(InvalidAmountException.class);
            assertThat(wallet.balance().amount()).isEqualByComparingTo("1000.00");
        }

        @Test
        @DisplayName("AC-02.2 金額為 0 時拒絕且餘額不變")
        void 金額為零() {
            Wallet wallet = activeWalletWith1000();

            assertThatThrownBy(() -> wallet.debit(BigDecimal.ZERO, TWD))
                    .isInstanceOf(InvalidAmountException.class);
            assertThat(wallet.balance().amount()).isEqualByComparingTo("1000.00");
        }

        @Test
        @DisplayName("AC-02.2 金額為負數時拒絕且餘額不變")
        void 金額為負() {
            Wallet wallet = activeWalletWith1000();

            assertThatThrownBy(() -> wallet.debit(new BigDecimal("-100"), TWD))
                    .isInstanceOf(InvalidAmountException.class);
            assertThat(wallet.balance().amount()).isEqualByComparingTo("1000.00");
        }

        @Test
        @DisplayName("AC-02.6 金額小數超過 2 位時拒絕且餘額不變")
        void 小數位溢位() {
            Wallet wallet = activeWalletWith1000();

            assertThatThrownBy(() -> wallet.debit(new BigDecimal("100.005"), TWD))
                    .isInstanceOf(InvalidAmountException.class);
            assertThat(wallet.balance().amount()).isEqualByComparingTo("1000.00");
        }

        @Test
        @DisplayName("AC-02.3 幣別不一致時拒絕且餘額不變")
        void 幣別不一致() {
            Wallet wallet = activeWalletWith1000();

            assertThatThrownBy(() -> wallet.debit(new BigDecimal("100"), "USD"))
                    .isInstanceOf(CurrencyMismatchException.class);
            assertThat(wallet.balance().amount()).isEqualByComparingTo("1000.00");
        }

        @Test
        @DisplayName("AC-02.4 已凍結時禁止扣款且餘額不變")
        void 已凍結() {
            Wallet wallet = frozenWalletWith1000();

            assertThatThrownBy(() -> wallet.debit(new BigDecimal("100"), TWD))
                    .isInstanceOf(WalletFrozenException.class);
            assertThat(wallet.balance().amount()).isEqualByComparingTo("1000.00");
        }

        @Test
        @DisplayName("AC-02.4 已凍結時即使金額為 null 也先回凍結錯誤（凍結優先於金額檢核）")
        void 已凍結優先於金額檢核() {
            Wallet wallet = frozenWalletWith1000();

            assertThatThrownBy(() -> wallet.debit(null, TWD))
                    .isInstanceOf(WalletFrozenException.class);
        }

        @Test
        @DisplayName("AC-02.4 已凍結時即使幣別不符也先回凍結錯誤（凍結優先於幣別檢核）")
        void 已凍結優先於幣別檢核() {
            Wallet wallet = frozenWalletWith1000();

            assertThatThrownBy(() -> wallet.debit(new BigDecimal("100"), "USD"))
                    .isInstanceOf(WalletFrozenException.class);
        }

        @Test
        @DisplayName("AC-02.5 餘額不足時拒絕且餘額不變")
        void 餘額不足() {
            Wallet wallet = activeWalletWith1000();

            assertThatThrownBy(() -> wallet.debit(new BigDecimal("1000.01"), TWD))
                    .isInstanceOf(InsufficientBalanceException.class);
            assertThat(wallet.balance().amount()).isEqualByComparingTo("1000.00");
        }
    }

    @Nested
    @DisplayName("入帳（US-03）")
    class Credit {

        @Test
        @DisplayName("AC-03.1 正常入帳：餘額增加且更新時間被更新")
        void 正常入帳() {
            Wallet wallet = activeWalletWith1000();
            LocalDateTime before = wallet.updatedAt();

            wallet.credit(new BigDecimal("250.25"), TWD);

            assertThat(wallet.balance().amount()).isEqualByComparingTo("1250.25");
            assertThat(wallet.updatedAt()).isAfter(before);
        }

        @Test
        @DisplayName("AC-03.2 金額為 0 或負數時拒絕且餘額不變")
        void 金額非正數() {
            Wallet wallet = activeWalletWith1000();

            assertThatThrownBy(() -> wallet.credit(BigDecimal.ZERO, TWD))
                    .isInstanceOf(InvalidAmountException.class);
            assertThatThrownBy(() -> wallet.credit(new BigDecimal("-1"), TWD))
                    .isInstanceOf(InvalidAmountException.class);
            assertThat(wallet.balance().amount()).isEqualByComparingTo("1000.00");
        }

        @Test
        @DisplayName("AC-03.5 金額小數超過 2 位時拒絕且餘額不變")
        void 小數位溢位() {
            Wallet wallet = activeWalletWith1000();

            assertThatThrownBy(() -> wallet.credit(new BigDecimal("0.001"), TWD))
                    .isInstanceOf(InvalidAmountException.class);
            assertThat(wallet.balance().amount()).isEqualByComparingTo("1000.00");
        }

        @Test
        @DisplayName("AC-03.3 幣別不一致時拒絕且餘額不變")
        void 幣別不一致() {
            Wallet wallet = activeWalletWith1000();

            assertThatThrownBy(() -> wallet.credit(new BigDecimal("100"), "USD"))
                    .isInstanceOf(CurrencyMismatchException.class);
            assertThat(wallet.balance().amount()).isEqualByComparingTo("1000.00");
        }

        @Test
        @DisplayName("AC-03.4 已凍結時即使金額為 0 也先回凍結錯誤（凍結優先）")
        void 已凍結優先於金額檢核() {
            Wallet wallet = frozenWalletWith1000();

            assertThatThrownBy(() -> wallet.credit(BigDecimal.ZERO, TWD))
                    .isInstanceOf(WalletFrozenException.class);
        }

        @Test
        @DisplayName("AC-03.4 已凍結時禁止入帳且餘額不變")
        void 已凍結() {
            Wallet wallet = frozenWalletWith1000();

            assertThatThrownBy(() -> wallet.credit(new BigDecimal("100"), TWD))
                    .isInstanceOf(WalletFrozenException.class);
            assertThat(wallet.balance().amount()).isEqualByComparingTo("1000.00");
        }
    }

    @Nested
    @DisplayName("凍結（US-04）")
    class Freeze {

        @Test
        @DisplayName("AC-04.1 正常凍結：狀態變為 FROZEN、餘額不變、更新時間被更新")
        void 正常凍結() {
            Wallet wallet = activeWalletWith1000();
            LocalDateTime before = wallet.updatedAt();

            wallet.freeze();

            assertThat(wallet.status()).isEqualTo(WalletStatus.FROZEN);
            assertThat(wallet.balance().amount()).isEqualByComparingTo("1000.00");
            assertThat(wallet.updatedAt()).isAfter(before);
        }

        @Test
        @DisplayName("AC-04.2 重複凍結時拒絕")
        void 重複凍結() {
            Wallet wallet = frozenWalletWith1000();

            assertThatThrownBy(wallet::freeze)
                    .isInstanceOf(WalletAlreadyFrozenException.class);
        }
    }
}
