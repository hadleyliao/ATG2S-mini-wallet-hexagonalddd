package com.example.mini_wallet_hexagonalddd.web.dto;

import java.math.BigDecimal;

/** 入帳的 HTTP 請求（轉換鏈①）。前端送出 {@code {"currency":"TWD","amount":100}}。 */
public record CreditWalletRequest(BigDecimal amount, String currency) {
}
