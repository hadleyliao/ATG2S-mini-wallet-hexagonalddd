package com.example.mini_wallet_hexagonalddd.domain.port.in;

import java.math.BigDecimal;

/**
 * 扣款的用例輸入（US-02）：二轉的產物，也是用例唯一認得的輸入型別。
 * <p>web 層把一轉的 {@code DebitWalletRequest}（HTTP 契約）轉成本型別後才送進用例，
 * 用例因此完全不知道 HTTP 長什麼樣。對照 MVC 版：它沒有這一轉，Service 直接收 HTTP 請求物件。
 */
public record DebitWalletCommand(String walletId, BigDecimal amount, String currency) {
}
