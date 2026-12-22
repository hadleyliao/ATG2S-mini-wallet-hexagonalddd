package com.example.mini_wallet_hexagonalddd.domain.model;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.example.mini_wallet_hexagonalddd.domain.exception.CurrencyMismatchException;
import com.example.mini_wallet_hexagonalddd.domain.exception.InvalidAmountException;

/**
 * Money 值物件單元測試：純 JUnit 5，零框架依賴、不需要資料庫。
 * <p>對應 specs/requirements.md 的共通契約約定（金額小數位、幣別正規化與長度上限）。
 */
@DisplayName("Money 值物件")
class MoneyTest {

    @Test
    @DisplayName("幣別會 trim 並轉為大寫（AC-01.5）")
    void of_正規化幣別() {
        Money money = Money.of(new BigDecimal("100"), "  twd  ");

        assertThat(money.currency()).isEqualTo("TWD");
        assertThat(money.amount()).isEqualByComparingTo("100");
    }

    @Test
    @DisplayName("允許小數 2 位")
    void of_允許兩位小數() {
        Money money = Money.of(new BigDecimal("100.05"), "TWD");

        assertThat(money.amount()).isEqualByComparingTo("100.05");
    }

    @Test
    @DisplayName("尾端補零不算小數位溢位：100.500 的有效小數位是 2 位")
    void of_尾端補零() {
        Money money = Money.of(new BigDecimal("100.500"), "TWD");

        assertThat(money.amount()).isEqualByComparingTo("100.5");
    }

    @Test
    @DisplayName("金額為 null 時拒絕")
    void of_金額為null() {
        assertThatThrownBy(() -> Money.of(null, "TWD"))
                .isInstanceOf(InvalidAmountException.class);
    }

    @Test
    @DisplayName("小數位超過 2 位時拒絕，不四捨五入（AC-01.4 / AC-02.6 / AC-03.5）")
    void of_小數位溢位() {
        assertThatThrownBy(() -> Money.of(new BigDecimal("100.005"), "TWD"))
                .isInstanceOf(InvalidAmountException.class);
    }

    @Test
    @DisplayName("幣別為 null 時拒絕")
    void of_幣別為null() {
        assertThatThrownBy(() -> Money.of(new BigDecimal("100"), null))
                .isInstanceOf(CurrencyMismatchException.class);
    }

    @Test
    @DisplayName("幣別為空白時拒絕")
    void of_幣別為空白() {
        assertThatThrownBy(() -> Money.of(new BigDecimal("100"), "   "))
                .isInstanceOf(CurrencyMismatchException.class);
    }

    @Test
    @DisplayName("幣別長度超過 10 時拒絕（對應 DB currency VARCHAR(10)）")
    void of_幣別長度超限() {
        assertThatThrownBy(() -> Money.of(new BigDecimal("100"), "ABCDEFGHIJK"))
                .isInstanceOf(CurrencyMismatchException.class);
    }

    @Test
    @DisplayName("相同幣別可相加")
    void plus_相同幣別() {
        Money result = Money.of(new BigDecimal("100.50"), "TWD")
                .plus(Money.of(new BigDecimal("0.50"), "TWD"));

        assertThat(result.amount()).isEqualByComparingTo("101.00");
        assertThat(result.currency()).isEqualTo("TWD");
    }

    @Test
    @DisplayName("相同幣別可相減")
    void minus_相同幣別() {
        Money result = Money.of(new BigDecimal("100.00"), "TWD")
                .minus(Money.of(new BigDecimal("30.50"), "TWD"));

        assertThat(result.amount()).isEqualByComparingTo("69.50");
    }

    @Test
    @DisplayName("不同幣別不可相加")
    void plus_幣別不同() {
        Money twd = Money.of(new BigDecimal("100"), "TWD");
        Money usd = Money.of(new BigDecimal("100"), "USD");

        assertThatThrownBy(() -> twd.plus(usd))
                .isInstanceOf(CurrencyMismatchException.class);
    }

    @Test
    @DisplayName("不同幣別不可相減")
    void minus_幣別不同() {
        Money twd = Money.of(new BigDecimal("100"), "TWD");
        Money usd = Money.of(new BigDecimal("100"), "USD");

        assertThatThrownBy(() -> twd.minus(usd))
                .isInstanceOf(CurrencyMismatchException.class);
    }

    @Test
    @DisplayName("isPositive / isNegative 正確判斷正負與零")
    void 正負判斷() {
        assertThat(Money.of(new BigDecimal("0.01"), "TWD").isPositive()).isTrue();
        assertThat(Money.of(BigDecimal.ZERO, "TWD").isPositive()).isFalse();
        assertThat(Money.of(new BigDecimal("-0.01"), "TWD").isNegative()).isTrue();
        assertThat(Money.of(BigDecimal.ZERO, "TWD").isNegative()).isFalse();
    }
}
