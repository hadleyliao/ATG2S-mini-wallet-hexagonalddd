package com.example.mini_wallet_hexagonalddd.web.dto;

import java.math.BigDecimal;

/**
 * 扣款的 HTTP 請求（轉換鏈①）。前端送出 {@code {"currency":"TWD","amount":100}}。
 * <p>注意：前端以 {@code Number(input)} 取值，空字串會變成 {@code 0}、非數字會變成 {@code null}，
 * 因此 {@code amount} 必須能安全承接 {@code null}（交由領域層回報 400，不可變成 500）。
 */
public record DebitWalletRequest(BigDecimal amount, String currency) {
}
