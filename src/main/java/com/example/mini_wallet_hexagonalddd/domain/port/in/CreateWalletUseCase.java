package com.example.mini_wallet_hexagonalddd.domain.port.in;

/**
 * 輸入埠：建立錢包（US-01）。
 * <p>由 application 的服務實作、由 web 的 Controller 呼叫。
 */
public interface CreateWalletUseCase {

    /**
     * 建立錢包，初始狀態為 ACTIVE。
     * <p>錢包編號已存在時拋出 WalletAlreadyExistsException（對外 400）。
     */
    WalletResult create(CreateWalletCommand command);
}
