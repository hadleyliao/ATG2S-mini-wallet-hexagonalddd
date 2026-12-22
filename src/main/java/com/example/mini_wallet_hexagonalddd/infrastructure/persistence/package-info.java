/**
 * 持久化 Adapter：實作 domain.port.out.WalletRepositoryPort。
 * <p>包含 Spring Data JPA Repository、Entity 與 Domain 的雙向 Mapper，
 * 以及同一錢包異動所需的悲觀寫鎖（PESSIMISTIC_WRITE）查詢。
 */
package com.example.mini_wallet_hexagonalddd.infrastructure.persistence;
