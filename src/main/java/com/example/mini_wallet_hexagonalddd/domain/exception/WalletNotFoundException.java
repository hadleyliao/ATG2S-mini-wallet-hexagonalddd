package com.example.mini_wallet_hexagonalddd.domain.exception;

/**
 * 查無指定錢包。
 * <p>本例外是唯一對應 HTTP 404 的領域例外，其餘一律 400。
 * <p>對照三層式 MVC：MVC 版查無錢包丟的是 IllegalArgumentException，對外變成 400，
 * 呼叫端分不出「參數錯」與「資料不存在」；本版用專屬型別把這兩件事分開。
 */
public class WalletNotFoundException extends WalletDomainException {

    public WalletNotFoundException(String message) {
        super(message);
    }
}
