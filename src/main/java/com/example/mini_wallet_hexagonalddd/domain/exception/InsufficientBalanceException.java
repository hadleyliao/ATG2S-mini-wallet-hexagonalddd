package com.example.mini_wallet_hexagonalddd.domain.exception;

/**
 * 餘額不足，扣款後將小於 0。
 */
public class InsufficientBalanceException extends WalletDomainException {

    public InsufficientBalanceException(String message) {
        super(message);
    }
}
