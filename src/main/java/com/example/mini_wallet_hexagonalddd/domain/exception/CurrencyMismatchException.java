package com.example.mini_wallet_hexagonalddd.domain.exception;

/**
 * 幣別不合法或與錢包幣別不一致（含為空、長度超過 10）。
 */
public class CurrencyMismatchException extends WalletDomainException {

    public CurrencyMismatchException(String message) {
        super(message);
    }
}
