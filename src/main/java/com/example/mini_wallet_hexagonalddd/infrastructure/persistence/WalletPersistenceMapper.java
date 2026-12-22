package com.example.mini_wallet_hexagonalddd.infrastructure.persistence;

import com.example.mini_wallet_hexagonalddd.domain.model.Wallet;
import com.example.mini_wallet_hexagonalddd.domain.model.WalletStatus;
import com.example.mini_wallet_hexagonalddd.infrastructure.persistence.entity.WalletJpaEntity;

/**
 * Entity ⇄ Domain 雙向轉換（轉換鏈的⑤⑥段，見 design.md §4.2）。
 * <p>這一層的存在，就是為了讓聚合根不必為了遷就資料表而掛 JPA 註解。
 * 對照三層式 MVC：MVC 版沒有這個轉換，Service 直接拿 {@code WalletEntity} 當資料載體流通。
 * <p>純函式、無狀態，故以靜態方法提供，不另外註冊成 Spring Bean。
 */
public final class WalletPersistenceMapper {

    private WalletPersistenceMapper() {
    }

    /** 資料表 → 聚合根。{@code Wallet.restore} 會重新套用全部不變量，資料被改壞就組不出聚合。 */
    public static Wallet toDomain(WalletJpaEntity entity) {
        return Wallet.restore(
                entity.getWalletId(),
                entity.getCurrency(),
                entity.getBalance(),
                WalletStatus.valueOf(entity.getStatus()),
                entity.getUpdatedAt());
    }

    /** 聚合根 → 資料表。狀態列舉在此才被攤平成字串。 */
    public static WalletJpaEntity toEntity(Wallet wallet) {
        return new WalletJpaEntity(
                wallet.id(),
                wallet.balance().currency(),
                wallet.balance().amount(),
                wallet.status().name(),
                wallet.updatedAt());
    }
}
