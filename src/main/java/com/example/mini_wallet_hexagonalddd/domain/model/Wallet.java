package com.example.mini_wallet_hexagonalddd.domain.model;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Objects;

import com.example.mini_wallet_hexagonalddd.domain.exception.CurrencyMismatchException;
import com.example.mini_wallet_hexagonalddd.domain.exception.InsufficientBalanceException;
import com.example.mini_wallet_hexagonalddd.domain.exception.InvalidAmountException;
import com.example.mini_wallet_hexagonalddd.domain.exception.InvalidWalletIdException;
import com.example.mini_wallet_hexagonalddd.domain.exception.WalletAlreadyFrozenException;
import com.example.mini_wallet_hexagonalddd.domain.exception.WalletFrozenException;

/**
 * 錢包聚合根（Aggregate Root）。
 * <p>餘額、幣別與狀態的所有不變量都由本類別守護，且<b>完全不依賴框架</b>：
 * 不知道 HTTP、不知道 JPA、不知道資料表長什麼樣。
 * <p>對照三層式 MVC：MVC 版的規則散落在 Service，資料則以可被任意 setter 改動的
 * Entity 流通；本版只能透過 create / restore 取得錢包，且只能透過
 * debit / credit / freeze 改變狀態，造不出不合法的錢包。
 */
public class Wallet {

    private final String id;
    private Money balance;
    private WalletStatus status;
    private LocalDateTime updatedAt;

    private Wallet(String id, Money balance, WalletStatus status, LocalDateTime updatedAt) {
        this.id = id;
        this.balance = balance;
        this.status = status;
        this.updatedAt = updatedAt;
    }

    /**
     * 建立新錢包，初始狀態為 ACTIVE。
     *
     * @throws InvalidWalletIdException  錢包編號為 null 或空白
     * @throws CurrencyMismatchException 幣別為空或長度超過 10
     * @throws InvalidAmountException    初始餘額為 null、小於 0 或小數位超過 2 位
     */
    public static Wallet create(String walletId, String currency, BigDecimal initialBalance) {
        return new Wallet(requireValidId(walletId),
                requireNonNegativeBalance(initialBalance, currency),
                WalletStatus.ACTIVE,
                LocalDateTime.now());
    }

    /**
     * 由既有資料還原錢包（給持久層的 Mapper 用）。
     * <p>刻意套用與 create 相同的不變量檢核：就算資料表被手動改壞，
     * 也組不出一個不合法的聚合。
     * <p>status 與 updatedAt 為 null 時視為程式錯誤（呼叫端傳錯），
     * 而非業務違規，故拋 NullPointerException 而不是領域例外。
     */
    public static Wallet restore(String walletId,
                                 String currency,
                                 BigDecimal balance,
                                 WalletStatus status,
                                 LocalDateTime updatedAt) {
        return new Wallet(requireValidId(walletId),
                requireNonNegativeBalance(balance, currency),
                Objects.requireNonNull(status, "錢包狀態不可為 null"),
                Objects.requireNonNull(updatedAt, "更新時間不可為 null"));
    }

    /**
     * 扣款。檢核順序：<b>未凍結（最優先）</b> → 金額合法且大於 0 → 幣別一致 → 扣款後餘額不為負。
     * <p>凍結是「帳戶層級」的狀態，不是交易層級的驗證：凍結戶連一筆格式錯誤的交易都不該被受理，
     * 因此先擋凍結再驗其餘條件。此處<b>刻意與 MVC 對照版不同</b>（MVC 版先驗金額再驗凍結）。
     *
     * @throws InvalidAmountException       金額為 null、小於等於 0 或小數位超過 2 位
     * @throws WalletFrozenException        錢包已凍結
     * @throws CurrencyMismatchException    幣別與錢包不一致
     * @throws InsufficientBalanceException 餘額不足
     */
    public void debit(BigDecimal amount, String currency) {
        requireNotFrozen("扣款");
        Money requested = requirePositiveAmount(amount, currency, "扣款");
        requireSameCurrency(requested, "扣款");

        Money remaining = this.balance.minus(requested);
        if (remaining.isNegative()) {
            throw new InsufficientBalanceException("餘額不足");
        }

        this.balance = remaining;
        touch();
    }

    /**
     * 入帳。檢核順序：<b>未凍結（最優先）</b> → 金額合法且大於 0 → 幣別一致。
     * <p>理由同 debit：凍結戶一律不受理任何異動。
     *
     * @throws InvalidAmountException    金額為 null、小於等於 0 或小數位超過 2 位
     * @throws WalletFrozenException     錢包已凍結
     * @throws CurrencyMismatchException 幣別與錢包不一致
     */
    public void credit(BigDecimal amount, String currency) {
        requireNotFrozen("入帳");
        Money requested = requirePositiveAmount(amount, currency, "入帳");
        requireSameCurrency(requested, "入帳");

        this.balance = this.balance.plus(requested);
        touch();
    }

    /**
     * 凍結錢包，餘額不變。
     *
     * @throws WalletAlreadyFrozenException 錢包已經是凍結狀態
     */
    public void freeze() {
        if (this.status == WalletStatus.FROZEN) {
            throw new WalletAlreadyFrozenException("錢包已經是凍結狀態");
        }
        this.status = WalletStatus.FROZEN;
        touch();
    }

    public String id() {
        return id;
    }

    public Money balance() {
        return balance;
    }

    public WalletStatus status() {
        return status;
    }

    public LocalDateTime updatedAt() {
        return updatedAt;
    }

    private static String requireValidId(String walletId) {
        if (walletId == null || walletId.isBlank()) {
            throw new InvalidWalletIdException("錢包編號不可為空");
        }
        return walletId.trim();
    }

    private static Money requireNonNegativeBalance(BigDecimal balance, String currency) {
        Money money = Money.of(balance, currency);
        if (money.isNegative()) {
            throw new InvalidAmountException("餘額不可小於 0");
        }
        return money;
    }

    private static Money requirePositiveAmount(BigDecimal amount, String currency, String action) {
        Money money = Money.of(amount, currency);
        if (!money.isPositive()) {
            throw new InvalidAmountException(action + "金額必須大於 0");
        }
        return money;
    }

    private void requireNotFrozen(String action) {
        if (this.status == WalletStatus.FROZEN) {
            throw new WalletFrozenException("錢包已凍結，禁止" + action);
        }
    }

    private void requireSameCurrency(Money requested, String action) {
        if (!this.balance.currency().equals(requested.currency())) {
            throw new CurrencyMismatchException(action + "幣別與錢包幣別不一致");
        }
    }

    private void touch() {
        this.updatedAt = LocalDateTime.now();
    }
}
