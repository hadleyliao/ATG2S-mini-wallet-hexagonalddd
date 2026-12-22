package com.example.mini_wallet_hexagonalddd.application.service;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.example.mini_wallet_hexagonalddd.domain.exception.WalletAlreadyExistsException;
import com.example.mini_wallet_hexagonalddd.domain.exception.WalletNotFoundException;
import com.example.mini_wallet_hexagonalddd.domain.model.Wallet;
import com.example.mini_wallet_hexagonalddd.domain.port.in.CreateWalletCommand;
import com.example.mini_wallet_hexagonalddd.domain.port.in.CreateWalletUseCase;
import com.example.mini_wallet_hexagonalddd.domain.port.in.CreditWalletCommand;
import com.example.mini_wallet_hexagonalddd.domain.port.in.CreditWalletUseCase;
import com.example.mini_wallet_hexagonalddd.domain.port.in.DebitWalletCommand;
import com.example.mini_wallet_hexagonalddd.domain.port.in.DebitWalletUseCase;
import com.example.mini_wallet_hexagonalddd.domain.port.in.FreezeWalletUseCase;
import com.example.mini_wallet_hexagonalddd.domain.port.in.GetWalletUseCase;
import com.example.mini_wallet_hexagonalddd.domain.port.in.WalletResult;
import com.example.mini_wallet_hexagonalddd.domain.port.out.WalletRepositoryPort;

/**
 * 錢包用例協調服務：實作五個輸入埠，只負責「取得聚合 → 呼叫業務方法 → 存回」的流程編排，
 * 業務規則本身一律留在 {@code domain}。
 * <p>本類別只認得 {@link WalletRepositoryPort} 這個介面，不知道 JPA、不知道 MSSQL，
 * 因此用例測試可以用記憶體假實作在毫秒內跑完、完全不需要資料庫或 Spring context。
 * <p>交易邊界畫在這一層：異動用例開寫入交易並以加鎖方式讀取聚合，查詢用例為唯讀、不加鎖。
 * 任何一步拋出例外都會整筆回滾，確保「失敗時不寫入錯誤的餘額或狀態」。
 */
@Service
@Transactional
public class WalletApplicationService implements
        CreateWalletUseCase,
        DebitWalletUseCase,
        CreditWalletUseCase,
        FreezeWalletUseCase,
        GetWalletUseCase {

    private final WalletRepositoryPort walletRepository;

    public WalletApplicationService(WalletRepositoryPort walletRepository) {
        this.walletRepository = walletRepository;
    }

    /**
     * 建立錢包（US-01）。
     * <p>先由聚合根驗證輸入（編號／幣別／金額），再檢查編號是否重複：
     * 這樣非法輸入會得到明確的 400，而不是把 null 編號丟進資料庫查詢而炸成 500。
     */
    @Override
    public WalletResult create(CreateWalletCommand command) {
        Wallet wallet = Wallet.create(command.walletId(), command.currency(), command.initialBalance());

        if (walletRepository.existsById(wallet.id())) {
            throw new WalletAlreadyExistsException("錢包已存在: " + wallet.id());
        }

        return WalletResult.from(walletRepository.save(wallet));
    }

    /** 扣款（US-02）。 */
    @Override
    public WalletResult debit(DebitWalletCommand command) {
        Wallet wallet = loadForUpdate(command.walletId());
        wallet.debit(command.amount(), command.currency());
        return WalletResult.from(walletRepository.save(wallet));
    }

    /** 入帳（US-03）。 */
    @Override
    public WalletResult credit(CreditWalletCommand command) {
        Wallet wallet = loadForUpdate(command.walletId());
        wallet.credit(command.amount(), command.currency());
        return WalletResult.from(walletRepository.save(wallet));
    }

    /** 凍結錢包（US-04）。 */
    @Override
    public WalletResult freeze(String walletId) {
        Wallet wallet = loadForUpdate(walletId);
        wallet.freeze();
        return WalletResult.from(walletRepository.save(wallet));
    }

    /** 查詢錢包（US-05）：唯讀交易、不加鎖、不存檔。 */
    @Override
    @Transactional(readOnly = true)
    public WalletResult get(String walletId) {
        Wallet wallet = walletRepository.findById(walletId)
                .orElseThrow(() -> walletNotFound(walletId));
        return WalletResult.from(wallet);
    }

    /**
     * 取得聚合並在交易結束前獨占它（扣款／入帳／凍結共用）。
     * <p>查無錢包時直接拋例外，因此後續的 save 永遠不會被執行——對應
     * AC-02.7／AC-03.6／AC-04.3 的「查無錢包不得寫入任何資料」。
     */
    private Wallet loadForUpdate(String walletId) {
        return walletRepository.findByIdForUpdate(walletId)
                .orElseThrow(() -> walletNotFound(walletId));
    }

    private static WalletNotFoundException walletNotFound(String walletId) {
        return new WalletNotFoundException("找不到錢包: " + walletId);
    }
}
