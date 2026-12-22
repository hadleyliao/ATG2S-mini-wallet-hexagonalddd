package com.example.mini_wallet_hexagonalddd.domain.port.in;

import java.math.BigDecimal;

/**
 * 入帳的用例輸入（US-03）：二轉的產物，也是用例唯一認得的輸入型別。
 * <p>理由同 {@link DebitWalletCommand}：讓用例與 HTTP 契約徹底脫鉤。
 */
public record CreditWalletCommand(String walletId, BigDecimal amount, String currency) {
}
