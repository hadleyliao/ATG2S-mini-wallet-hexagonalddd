package com.example.mini_wallet_hexagonalddd.domain.exception;

/**
 * 錢包編號已存在，不可重複建立（AC-01.2）。
 */
public class WalletAlreadyExistsException extends WalletDomainException {

    public WalletAlreadyExistsException(String message) {
        super(message);
    }
}
