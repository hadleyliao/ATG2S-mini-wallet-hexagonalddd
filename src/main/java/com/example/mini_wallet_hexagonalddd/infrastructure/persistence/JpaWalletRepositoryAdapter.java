package com.example.mini_wallet_hexagonalddd.infrastructure.persistence;

import java.util.Optional;

import org.springframework.stereotype.Repository;

import com.example.mini_wallet_hexagonalddd.domain.model.Wallet;
import com.example.mini_wallet_hexagonalddd.domain.port.out.WalletRepositoryPort;
import com.example.mini_wallet_hexagonalddd.infrastructure.persistence.entity.WalletJpaEntity;

/**
 * 輸出埠的 JPA 實作（Outbound Adapter）。
 * <p>依賴反轉在這裡成形：介面由 {@code domain} 定義，實作放在最外層，
 * 箭頭因此由外向內。核心完全不知道本類別存在——證據是在本類別出現之前，
 * 用例測試就已經用記憶體假實作跑完 16 個案例。
 */
@Repository
public class JpaWalletRepositoryAdapter implements WalletRepositoryPort {

    private final WalletJpaRepository walletJpaRepository;

    public JpaWalletRepositoryAdapter(WalletJpaRepository walletJpaRepository) {
        this.walletJpaRepository = walletJpaRepository;
    }

    @Override
    public Optional<Wallet> findById(String walletId) {
        return walletJpaRepository.findById(walletId).map(WalletPersistenceMapper::toDomain);
    }

    @Override
    public Optional<Wallet> findByIdForUpdate(String walletId) {
        return walletJpaRepository.findByIdForUpdate(walletId).map(WalletPersistenceMapper::toDomain);
    }

    @Override
    public Wallet save(Wallet wallet) {
        WalletJpaEntity saved = walletJpaRepository.save(WalletPersistenceMapper.toEntity(wallet));
        return WalletPersistenceMapper.toDomain(saved);
    }

    @Override
    public boolean existsById(String walletId) {
        return walletJpaRepository.existsById(walletId);
    }
}
