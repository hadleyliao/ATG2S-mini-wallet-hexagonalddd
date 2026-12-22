/**
 * 領域模型（Aggregate Root 與 Value Object）。
 * <p>Wallet（聚合根）、Money（值物件）、WalletStatus（列舉）。
 * <p>餘額、幣別、狀態流轉與扣款/入帳/凍結規則皆封裝於此，不含持久化或 JSON 註解。
 */
package com.example.mini_wallet_hexagonalddd.domain.model;
