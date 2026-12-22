package com.example.mini_wallet_hexagonalddd.domain.port.out;

import java.util.Optional;

import com.example.mini_wallet_hexagonalddd.domain.model.Wallet;

/**
 * 輸出埠（Outbound Port）：核心「需要」的錢包儲存能力。
 * <p>介面由核心定義、由 infrastructure 實作，依賴方向因此由外向內反轉。
 * <p>對照三層式 MVC：MVC 版的 Service 直接 import Spring Data 的
 * {@code WalletRepository} 與 {@code WalletEntity}，Service 離不開 JPA；
 * 本版的用例只認得這個介面，換成 JDBC、MongoDB 或記憶體假實作都不必改核心一行程式。
 * <p>本介面刻意只出現 domain 型別（{@link Wallet}、String），沒有任何 JPA 或 HTTP 概念。
 */
public interface WalletRepositoryPort {

    /**
     * 查詢錢包（唯讀用途，不加鎖）。
     * <p>給 US-05 查詢錢包狀態使用。
     */
    Optional<Wallet> findById(String walletId);

    /**
     * 查詢錢包並取得獨占存取權，直到當前交易結束為止（扣款／入帳／凍結用）。
     * <p>核心的真正需求是「我要獨占地修改這個錢包」，避免兩筆併發異動讀到同一份餘額
     * 而發生遺失更新（AC-02.8）；至於用悲觀鎖、樂觀鎖還是條件式 UPDATE 達成，
     * 是 infrastructure 的實作細節，核心不需要知道。
     */
    Optional<Wallet> findByIdForUpdate(String walletId);

    /** 新增或更新錢包，回傳儲存後的結果。 */
    Wallet save(Wallet wallet);

    /** 錢包編號是否已存在（給 US-01 的重複建立檢查使用）。 */
    boolean existsById(String walletId);
}
