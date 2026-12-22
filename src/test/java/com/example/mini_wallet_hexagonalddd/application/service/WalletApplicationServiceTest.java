package com.example.mini_wallet_hexagonalddd.application.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.time.LocalDateTime;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import com.example.mini_wallet_hexagonalddd.application.fake.InMemoryWalletRepository;
import com.example.mini_wallet_hexagonalddd.domain.exception.InsufficientBalanceException;
import com.example.mini_wallet_hexagonalddd.domain.exception.WalletAlreadyExistsException;
import com.example.mini_wallet_hexagonalddd.domain.exception.WalletAlreadyFrozenException;
import com.example.mini_wallet_hexagonalddd.domain.exception.WalletFrozenException;
import com.example.mini_wallet_hexagonalddd.domain.exception.WalletNotFoundException;
import com.example.mini_wallet_hexagonalddd.domain.model.Wallet;
import com.example.mini_wallet_hexagonalddd.domain.model.WalletStatus;
import com.example.mini_wallet_hexagonalddd.domain.port.in.CreateWalletCommand;
import com.example.mini_wallet_hexagonalddd.domain.port.in.CreditWalletCommand;
import com.example.mini_wallet_hexagonalddd.domain.port.in.DebitWalletCommand;
import com.example.mini_wallet_hexagonalddd.domain.port.in.WalletResult;

/**
 * 用例協調層測試：搭配記憶體假實作的輸出埠，不需要資料庫、不需要 Spring context。
 * <p>驗證重點是「流程」而非業務規則本身（規則已在 WalletTest 驗過）：
 * 查無錢包是否回正確例外且不存檔、重複建立是否被擋、失敗時是否沒有寫入。
 */
@DisplayName("Wallet 用例協調服務")
class WalletApplicationServiceTest {

    private static final String WALLET_ID = "W001";
    private static final String TWD = "TWD";
    private static final String MISSING_ID = "NOT_EXIST";

    private InMemoryWalletRepository walletRepository;
    private WalletApplicationService service;

    @BeforeEach
    void setUp() {
        walletRepository = new InMemoryWalletRepository();
        service = new WalletApplicationService(walletRepository);
    }

    private void seedActiveWalletWith1000() {
        walletRepository.seed(Wallet.restore(WALLET_ID, TWD, new BigDecimal("1000.00"),
                WalletStatus.ACTIVE, LocalDateTime.now().minusDays(1)));
    }

    private void seedFrozenWalletWith1000() {
        walletRepository.seed(Wallet.restore(WALLET_ID, TWD, new BigDecimal("1000.00"),
                WalletStatus.FROZEN, LocalDateTime.now().minusDays(1)));
    }

    @Nested
    @DisplayName("建立錢包（US-01）")
    class Create {

        @Test
        @DisplayName("AC-01.1 建立成功：回傳 ACTIVE 錢包並存檔一次")
        void 建立成功() {
            WalletResult result = service.create(new CreateWalletCommand(WALLET_ID, TWD, new BigDecimal("1000")));

            assertThat(result.walletId()).isEqualTo(WALLET_ID);
            assertThat(result.currency()).isEqualTo(TWD);
            assertThat(result.balance()).isEqualByComparingTo("1000");
            assertThat(result.status()).isEqualTo(WalletStatus.ACTIVE);
            assertThat(result.updatedAt()).isNotNull();
            assertThat(walletRepository.saveCount()).isEqualTo(1);
        }

        @Test
        @DisplayName("AC-01.2 編號已存在：拒絕建立、既有資料不變、不存檔")
        void 重複建立() {
            seedActiveWalletWith1000();

            assertThatThrownBy(() -> service.create(new CreateWalletCommand(WALLET_ID, TWD, new BigDecimal("50"))))
                    .isInstanceOf(WalletAlreadyExistsException.class);

            assertThat(walletRepository.saveCount()).isZero();
            assertThat(walletRepository.stored(WALLET_ID)).get()
                    .extracting(wallet -> wallet.balance().amount())
                    .satisfies(balance -> assertThat((BigDecimal) balance).isEqualByComparingTo("1000.00"));
        }
    }

    @Nested
    @DisplayName("扣款（US-02）")
    class Debit {

        @Test
        @DisplayName("AC-02.1 扣款成功：餘額更新並存檔一次")
        void 扣款成功() {
            seedActiveWalletWith1000();

            WalletResult result = service.debit(new DebitWalletCommand(WALLET_ID, new BigDecimal("100.50"), TWD));

            assertThat(result.balance()).isEqualByComparingTo("899.50");
            assertThat(walletRepository.saveCount()).isEqualTo(1);
        }

        @Test
        @DisplayName("AC-02.7 查無錢包：拋出 WalletNotFoundException 且完全不存檔")
        void 查無錢包不存檔() {
            assertThatThrownBy(() -> service.debit(new DebitWalletCommand(MISSING_ID, new BigDecimal("100"), TWD)))
                    .isInstanceOf(WalletNotFoundException.class);

            assertThat(walletRepository.saveCount()).isZero();
        }

        @Test
        @DisplayName("AC-02.4 已凍結：拋出凍結例外且不存檔")
        void 已凍結不存檔() {
            seedFrozenWalletWith1000();

            assertThatThrownBy(() -> service.debit(new DebitWalletCommand(WALLET_ID, new BigDecimal("100"), TWD)))
                    .isInstanceOf(WalletFrozenException.class);

            assertThat(walletRepository.saveCount()).isZero();
        }

        @Test
        @DisplayName("AC-02.5 餘額不足：拋出例外且不存檔")
        void 餘額不足不存檔() {
            seedActiveWalletWith1000();

            assertThatThrownBy(() -> service.debit(new DebitWalletCommand(WALLET_ID, new BigDecimal("1000.01"), TWD)))
                    .isInstanceOf(InsufficientBalanceException.class);

            assertThat(walletRepository.saveCount()).isZero();
        }

        @Test
        @DisplayName("異動前選用 findByIdForUpdate 取得獨占存取權（只驗「選用」，鎖是否生效見 T-12）")
        void 扣款以加鎖方式讀取() {
            seedActiveWalletWith1000();

            service.debit(new DebitWalletCommand(WALLET_ID, new BigDecimal("100"), TWD));

            assertThat(walletRepository.findByIdForUpdateCount()).isEqualTo(1);
            assertThat(walletRepository.findByIdCount()).isZero();
        }

        @Test
        @DisplayName("本版不保證冪等：連送兩次相同扣款會被扣兩次（requirements.md §4.2 行為見證）")
        void 重送扣款會扣兩次() {
            seedActiveWalletWith1000();
            DebitWalletCommand command = new DebitWalletCommand(WALLET_ID, new BigDecimal("100.00"), TWD);

            service.debit(command);
            WalletResult second = service.debit(command);

            assertThat(second.balance()).isEqualByComparingTo("800.00");
            assertThat(walletRepository.saveCount()).isEqualTo(2);
        }
    }

    @Nested
    @DisplayName("入帳（US-03）")
    class Credit {

        @Test
        @DisplayName("AC-03.1 入帳成功：餘額增加並存檔一次")
        void 入帳成功() {
            seedActiveWalletWith1000();

            WalletResult result = service.credit(new CreditWalletCommand(WALLET_ID, new BigDecimal("250.25"), TWD));

            assertThat(result.balance()).isEqualByComparingTo("1250.25");
            assertThat(walletRepository.saveCount()).isEqualTo(1);
        }

        @Test
        @DisplayName("AC-03.6 查無錢包：拋出 WalletNotFoundException 且完全不存檔")
        void 查無錢包不存檔() {
            assertThatThrownBy(() -> service.credit(new CreditWalletCommand(MISSING_ID, new BigDecimal("100"), TWD)))
                    .isInstanceOf(WalletNotFoundException.class);

            assertThat(walletRepository.saveCount()).isZero();
        }
    }

    @Nested
    @DisplayName("凍結（US-04）")
    class Freeze {

        @Test
        @DisplayName("AC-04.1 凍結成功：狀態為 FROZEN、餘額不變並存檔一次")
        void 凍結成功() {
            seedActiveWalletWith1000();

            WalletResult result = service.freeze(WALLET_ID);

            assertThat(result.status()).isEqualTo(WalletStatus.FROZEN);
            assertThat(result.balance()).isEqualByComparingTo("1000.00");
            assertThat(walletRepository.saveCount()).isEqualTo(1);
        }

        @Test
        @DisplayName("AC-04.2 重複凍結：拋出例外且不存檔")
        void 重複凍結不存檔() {
            seedFrozenWalletWith1000();

            assertThatThrownBy(() -> service.freeze(WALLET_ID))
                    .isInstanceOf(WalletAlreadyFrozenException.class);

            assertThat(walletRepository.saveCount()).isZero();
        }

        @Test
        @DisplayName("AC-04.3 查無錢包：拋出 WalletNotFoundException 且完全不存檔")
        void 查無錢包不存檔() {
            assertThatThrownBy(() -> service.freeze(MISSING_ID))
                    .isInstanceOf(WalletNotFoundException.class);

            assertThat(walletRepository.saveCount()).isZero();
        }
    }

    @Nested
    @DisplayName("查詢（US-05）")
    class Get {

        @Test
        @DisplayName("AC-05.1 查詢成功：回傳編號、幣別、餘額、狀態與更新時間")
        void 查詢成功() {
            seedActiveWalletWith1000();

            WalletResult result = service.get(WALLET_ID);

            assertThat(result.walletId()).isEqualTo(WALLET_ID);
            assertThat(result.currency()).isEqualTo(TWD);
            assertThat(result.balance()).isEqualByComparingTo("1000.00");
            assertThat(result.status()).isEqualTo(WalletStatus.ACTIVE);
            assertThat(result.updatedAt()).isNotNull();
        }

        @Test
        @DisplayName("AC-05.2 查無錢包：拋出 WalletNotFoundException")
        void 查無錢包() {
            assertThatThrownBy(() -> service.get(MISSING_ID))
                    .isInstanceOf(WalletNotFoundException.class);
        }

        @Test
        @DisplayName("查詢為唯讀：選用不加鎖的 findById、且不存檔（design.md §6）")
        void 查詢不加鎖也不存檔() {
            seedActiveWalletWith1000();

            service.get(WALLET_ID);

            assertThat(walletRepository.findByIdCount()).isEqualTo(1);
            assertThat(walletRepository.findByIdForUpdateCount()).isZero();
            assertThat(walletRepository.saveCount()).isZero();
        }
    }
}
