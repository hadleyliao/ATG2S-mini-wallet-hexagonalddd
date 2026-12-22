package com.example.mini_wallet_hexagonalddd.domain.port.in;

/**
 * 輸入埠：錢包扣款（US-02）。
 * <p>查無錢包時拋出 WalletNotFoundException（對外 404），且不得寫入任何資料。
 */
public interface DebitWalletUseCase {

    WalletResult debit(DebitWalletCommand command);
}
