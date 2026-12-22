package com.example.mini_wallet_hexagonalddd.domain.exception;

/**
 * 錢包已凍結，禁止扣款與入帳。
 */
public class WalletFrozenException extends WalletDomainException {

    public WalletFrozenException(String message) {
        super(message);
    }
}
