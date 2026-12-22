package com.example.mini_wallet_hexagonalddd.domain.port.in;

/**
 * 輸入埠：查詢錢包狀態（US-05）。
 * <p>唯讀用例，不加鎖、不開寫入交易。
 */
public interface GetWalletUseCase {

    WalletResult get(String walletId);
}
