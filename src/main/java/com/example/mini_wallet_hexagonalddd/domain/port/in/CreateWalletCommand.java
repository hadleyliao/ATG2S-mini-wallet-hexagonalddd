package com.example.mini_wallet_hexagonalddd.domain.port.in;

import java.math.BigDecimal;

/**
 * 建立錢包的用例輸入（US-01）。
 * <p>刻意與 web 的 {@code CreateWalletRequest} 分開：用例不該知道 HTTP 契約長什麼樣。
 */
public record CreateWalletCommand(String walletId, String currency, BigDecimal initialBalance) {
}
