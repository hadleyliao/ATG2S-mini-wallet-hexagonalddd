package com.example.mini_wallet_hexagonalddd.domain.exception;

/**
 * 錢包已經是凍結狀態，不可重複凍結。
 */
public class WalletAlreadyFrozenException extends WalletDomainException {

    public WalletAlreadyFrozenException(String message) {
        super(message);
    }
}
