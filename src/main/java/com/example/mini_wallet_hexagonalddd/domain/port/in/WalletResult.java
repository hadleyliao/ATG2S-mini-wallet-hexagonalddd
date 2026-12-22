package com.example.mini_wallet_hexagonalddd.domain.port.in;

import java.math.BigDecimal;
import java.time.LocalDateTime;

import com.example.mini_wallet_hexagonalddd.domain.model.Wallet;
import com.example.mini_wallet_hexagonalddd.domain.model.WalletStatus;

/**
 * 用例的輸出結果：把聚合根攤平成跨層傳遞的資料。
 * <p>外層拿到的是這份唯讀快照，而不是 {@link Wallet} 聚合本身，
 * 所以 Controller 不可能繞過業務方法去改動錢包狀態。
 */
public record WalletResult(
        String walletId,
        String currency,
        BigDecimal balance,
        WalletStatus status,
        LocalDateTime updatedAt) {

    /** 由聚合根建立結果快照，集中一處轉換，避免每個用例各寫一遍。 */
    public static WalletResult from(Wallet wallet) {
        return new WalletResult(
                wallet.id(),
                wallet.balance().currency(),
                wallet.balance().amount(),
                wallet.status(),
                wallet.updatedAt());
    }
}
