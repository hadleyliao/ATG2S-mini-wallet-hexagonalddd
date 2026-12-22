package com.example.mini_wallet_hexagonalddd.web.dto;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;

import com.example.mini_wallet_hexagonalddd.domain.port.in.WalletResult;

/**
 * 錢包的 HTTP 回應（轉換鏈④，見 design.md §4.2）。
 * <p>金額在這裡才固定成 2 位小數：「顯示格式」是配接器的責任，不是領域模型的。
 * 聚合根算出的 1200.00 - 100.500 是 scale=3 的 1099.500，數值正確但不符 HTTP 契約與 DB 的 numeric(19,2)。
 * <p>狀態在這裡才從列舉攤平成字串——核心內部保持型別安全，HTTP 契約要的是 "ACTIVE" / "FROZEN"。
 * <p>對照三層式 MVC：MVC 版的 Service 直接回傳本型別，Service 因此綁死 HTTP 契約；
 * 本版的用例回傳 WalletResult，到最外層才轉成本型別。
 */
public record WalletResponse(
        String walletId,
        String currency,
        BigDecimal balance,
        String status,
        LocalDateTime updatedAt) {

    public static WalletResponse from(WalletResult result) {
        return new WalletResponse(
                result.walletId(),
                result.currency(),
                // UNNECESSARY：按規格不四捨五入。「有效小數位 ≤ 2」是領域不變量，
                // 所以此處捨掉的永遠只是尾零；若竟然拋例外，代表核心不變量已被破壞，寧可回 500 也不要默默改數字。
                result.balance().setScale(2, RoundingMode.UNNECESSARY),
                result.status().name(),
                result.updatedAt());
    }
}
