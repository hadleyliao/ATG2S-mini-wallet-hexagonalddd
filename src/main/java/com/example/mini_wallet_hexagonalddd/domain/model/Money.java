package com.example.mini_wallet_hexagonalddd.domain.model;

import java.math.BigDecimal;
import java.util.Locale;

import com.example.mini_wallet_hexagonalddd.domain.exception.CurrencyMismatchException;
import com.example.mini_wallet_hexagonalddd.domain.exception.InvalidAmountException;

/**
 * 金額值物件（Value Object）：金額 + 幣別，建立後不可變更。
 * <p>所有「金額長什麼樣子才合法」的規則都收斂在這裡：
 * 不可為 null、有效小數位最多 2 位、幣別不可為空且長度不超過 10、幣別自動正規化為大寫。
 * <p>注意：「必須大於 0」不是 Money 的規則（初始餘額可以是 0），由 Wallet 依情境判斷。
 */
public final class Money {

    /** 幣別長度上限，對應 DB 欄位 currency VARCHAR(10)。 */
    private static final int CURRENCY_MAX_LENGTH = 10;

    /** 金額小數位上限，對應 DB 欄位 balance DECIMAL(19,2)。 */
    private static final int SCALE_LIMIT = 2;

    private final BigDecimal amount;
    private final String currency;

    private Money(BigDecimal amount, String currency) {
        this.amount = amount;
        this.currency = currency;
    }

    /**
     * 建立金額。幣別會被 trim 並轉為大寫。
     *
     * @throws InvalidAmountException    金額為 null 或有效小數位超過 2 位
     * @throws CurrencyMismatchException 幣別為 null、空白或長度超過 10
     */
    public static Money of(BigDecimal amount, String currency) {
        if (amount == null) {
            throw new InvalidAmountException("金額不可為空");
        }
        // 以 stripTrailingZeros 取「有效」小數位：100.500 視為 2 位可接受，100.005 則拒絕。
        if (amount.stripTrailingZeros().scale() > SCALE_LIMIT) {
            throw new InvalidAmountException("金額小數位不可超過 " + SCALE_LIMIT + " 位：" + amount.toPlainString());
        }
        return new Money(amount, normalizeCurrency(currency));
    }

    private static String normalizeCurrency(String currency) {
        if (currency == null || currency.isBlank()) {
            throw new CurrencyMismatchException("幣別不可為空");
        }
        String normalized = currency.trim().toUpperCase(Locale.ROOT);
        if (normalized.length() > CURRENCY_MAX_LENGTH) {
            throw new CurrencyMismatchException("幣別長度不可超過 " + CURRENCY_MAX_LENGTH + " 碼：" + normalized);
        }
        return normalized;
    }

    public BigDecimal amount() {
        return amount;
    }

    public String currency() {
        return currency;
    }

    /**
     * 相加。
     *
     * @throws CurrencyMismatchException 兩者幣別不同
     */
    public Money plus(Money other) {
        requireSameCurrency(other);
        return new Money(this.amount.add(other.amount), this.currency);
    }

    /**
     * 相減（結果可能為負，是否允許由呼叫端判斷）。
     *
     * @throws CurrencyMismatchException 兩者幣別不同
     */
    public Money minus(Money other) {
        requireSameCurrency(other);
        return new Money(this.amount.subtract(other.amount), this.currency);
    }

    /** 金額是否大於 0。 */
    public boolean isPositive() {
        return amount.signum() > 0;
    }

    /** 金額是否小於 0。 */
    public boolean isNegative() {
        return amount.signum() < 0;
    }

    private void requireSameCurrency(Money other) {
        if (other == null) {
            throw new CurrencyMismatchException("運算對象不可為空");
        }
        if (!this.currency.equals(other.currency)) {
            throw new CurrencyMismatchException("幣別不一致：" + this.currency + " 與 " + other.currency);
        }
    }

    @Override
    public String toString() {
        return amount.toPlainString() + " " + currency;
    }
}
