/**
 * 輸出埠（Outbound Port / Driven Port）：對外相依的介面契約。
 * <p>WalletRepositoryPort 定義核心所「需要」的持久化能力，
 * 由 infrastructure.persistence 的 Adapter 實作（依賴反轉）。
 * <p>這正是與三層式 MVC 的關鍵差異：MVC 的 Service 直接依賴 Spring Data Repository，本層只依賴自己定義的介面。
 */
package com.example.mini_wallet_hexagonalddd.domain.port.out;
