package com.example.mini_wallet_hexagonalddd.web.dto;

import java.math.BigDecimal;

/**
 * 建立錢包的 HTTP 請求（轉換鏈①一轉的產物，見 design.md §4.2）。
 * <p>欄位名稱必須與前端測試控制台 {@code app.js} 送出的 JSON 一致：
 * {@code {"walletId":"W001","currency":"TWD","initialBalance":1000}}。
 * <p>本型別只活在 web 層，<b>不會被傳進用例</b>——Controller 會把它轉成 CreateWalletCommand（二轉）。
 */
public record CreateWalletRequest(String walletId, String currency, BigDecimal initialBalance) {
}
