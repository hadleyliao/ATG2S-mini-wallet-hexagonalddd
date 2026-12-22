package com.example.mini_wallet_hexagonalddd.domain.exception;

/**
 * 錢包編號不合法（為 null 或空白）。
 */
public class InvalidWalletIdException extends WalletDomainException {

    public InvalidWalletIdException(String message) {
        super(message);
    }
}
