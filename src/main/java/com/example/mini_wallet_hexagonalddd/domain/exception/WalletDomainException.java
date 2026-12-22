package com.example.mini_wallet_hexagonalddd.domain.exception;

/**
 * 領域例外的共同父類別。
 * <p>web 層的全域例外處理器可一次攔截本型別並轉譯為 HTTP 400，
 * 只有 WalletNotFoundException 另外對應 404。
 * <p>這正是與三層式 MVC 的差異之一：MVC 版一律丟 IllegalArgumentException /
 * IllegalStateException，無法從型別看出是哪一種業務違規。
 */
public abstract class WalletDomainException extends RuntimeException {

    protected WalletDomainException(String message) {
        super(message);
    }
}
