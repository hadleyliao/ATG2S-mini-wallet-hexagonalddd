package com.example.mini_wallet_hexagonalddd.domain.exception;

/**
 * 金額不合法（為 null、小於等於 0、小於 0 或小數位超過 2 位）。
 */
public class InvalidAmountException extends WalletDomainException {

    public InvalidAmountException(String message) {
        super(message);
    }
}
