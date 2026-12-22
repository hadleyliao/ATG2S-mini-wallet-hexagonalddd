package com.example.mini_wallet_hexagonalddd.domain.port.in;

/**
 * 輸入埠：凍結錢包（US-04）。
 * <p>只需要錢包編號，不另外包 Command 物件。
 */
public interface FreezeWalletUseCase {

    WalletResult freeze(String walletId);
}
