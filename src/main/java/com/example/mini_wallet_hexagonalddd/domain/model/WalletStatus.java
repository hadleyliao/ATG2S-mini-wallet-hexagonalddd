package com.example.mini_wallet_hexagonalddd.domain.model;

/**
 * 錢包狀態。
 * <p>本版只有兩種狀態、且只允許 ACTIVE 單向轉為 FROZEN（不提供解凍）。
 */
public enum WalletStatus {

    /** 正常，可扣款與入帳。 */
    ACTIVE,

    /** 已凍結，禁止任何金額異動。 */
    FROZEN
}
