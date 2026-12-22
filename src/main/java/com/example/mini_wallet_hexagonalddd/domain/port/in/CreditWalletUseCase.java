package com.example.mini_wallet_hexagonalddd.domain.port.in;

/**
 * 輸入埠：錢包入帳（US-03）。
 * <p>查無錢包時拋出 WalletNotFoundException（對外 404），且不得寫入任何資料。
 */
public interface CreditWalletUseCase {

    WalletResult credit(CreditWalletCommand command);
}
