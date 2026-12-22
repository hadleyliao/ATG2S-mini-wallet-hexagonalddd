package com.example.mini_wallet_hexagonalddd.application.fake;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

import com.example.mini_wallet_hexagonalddd.domain.model.Wallet;
import com.example.mini_wallet_hexagonalddd.domain.port.out.WalletRepositoryPort;

/**
 * 輸出埠的記憶體假實作（Fake），供用例測試使用。
 * <p>這個類別就是六角架構最直接的好處：用例測試完全不需要 MSSQL、不需要 Spring context，
 * 毫秒級跑完。對照三層式 MVC——MVC 版的 Service 直接相依 Spring Data 的 Repository 介面，
 * 要測就得 mock 框架型別或啟動 context。
 * <p>額外提供呼叫次數統計，讓測試能驗證「失敗時不存檔」這類流程要求。
 * <p><b>界線說明</b>：記憶體裡沒有交易邊界，所以 {@link #findByIdForUpdate} 與 {@link #findById}
 * 的行為完全相同，本類別<b>不模擬任何鎖</b>。它只能回答「用例選了哪一種讀取方式」；
 * 「鎖是否真的生效、併發扣款會不會超扣」必須由 T-12 連真實 MSSQL 的整合測試驗證。
 * 刻意不在此假裝有鎖——假的保證比沒有保證更危險。
 */
public class InMemoryWalletRepository implements WalletRepositoryPort {

    private final Map<String, Wallet> store = new HashMap<>();

    private int saveCount;
    private int findByIdCount;
    private int findByIdForUpdateCount;

    @Override
    public Optional<Wallet> findById(String walletId) {
        findByIdCount++;
        return Optional.ofNullable(store.get(walletId));
    }

    @Override
    public Optional<Wallet> findByIdForUpdate(String walletId) {
        findByIdForUpdateCount++;
        return Optional.ofNullable(store.get(walletId));
    }

    @Override
    public Wallet save(Wallet wallet) {
        saveCount++;
        store.put(wallet.id(), wallet);
        return wallet;
    }

    @Override
    public boolean existsById(String walletId) {
        return store.containsKey(walletId);
    }

    /** 直接塞入既有錢包，不計入 saveCount（建立測試前置資料用）。 */
    public void seed(Wallet wallet) {
        store.put(wallet.id(), wallet);
    }

    /** 目前儲存的錢包，用來驗證失敗時資料未被改動。 */
    public Optional<Wallet> stored(String walletId) {
        return Optional.ofNullable(store.get(walletId));
    }

    public int saveCount() {
        return saveCount;
    }

    public int findByIdCount() {
        return findByIdCount;
    }

    public int findByIdForUpdateCount() {
        return findByIdForUpdateCount;
    }
}
