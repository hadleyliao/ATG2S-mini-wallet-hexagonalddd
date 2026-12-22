package com.example.mini_wallet_hexagonalddd.web.controller;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.example.mini_wallet_hexagonalddd.domain.port.in.CreateWalletCommand;
import com.example.mini_wallet_hexagonalddd.domain.port.in.CreateWalletUseCase;
import com.example.mini_wallet_hexagonalddd.domain.port.in.CreditWalletCommand;
import com.example.mini_wallet_hexagonalddd.domain.port.in.CreditWalletUseCase;
import com.example.mini_wallet_hexagonalddd.domain.port.in.DebitWalletCommand;
import com.example.mini_wallet_hexagonalddd.domain.port.in.DebitWalletUseCase;
import com.example.mini_wallet_hexagonalddd.domain.port.in.FreezeWalletUseCase;
import com.example.mini_wallet_hexagonalddd.domain.port.in.GetWalletUseCase;
import com.example.mini_wallet_hexagonalddd.web.dto.CreateWalletRequest;
import com.example.mini_wallet_hexagonalddd.web.dto.CreditWalletRequest;
import com.example.mini_wallet_hexagonalddd.web.dto.DebitWalletRequest;
import com.example.mini_wallet_hexagonalddd.web.dto.WalletResponse;

/**
 * 錢包 REST 端點（Inbound Adapter），對應前端測試控制台的五個操作。
 * <p><b>本類別只依賴五個「用例介面」，不認識 WalletApplicationService 這個實作類別</b>——
 * 這是輸入埠的意義：換掉用例實作，Controller 一行不用改。
 * <p>職責只有三件事：把 HTTP 請求轉成 Command（二轉）、呼叫用例、把 WalletResult 轉成
 * HTTP 回應（四轉）。<b>沒有任何業務判斷</b>——沒有 if 檢查餘額、沒有檢查狀態。
 * 對照三層式 MVC：MVC 版的 Controller 把 Request DTO 原封不動丟給 Service，
 * Service 因此同時扛著 HTTP 契約與業務規則。
 */
@RestController
@RequestMapping("/api/wallets")
public class WalletController {

    private final CreateWalletUseCase createWalletUseCase;
    private final DebitWalletUseCase debitWalletUseCase;
    private final CreditWalletUseCase creditWalletUseCase;
    private final FreezeWalletUseCase freezeWalletUseCase;
    private final GetWalletUseCase getWalletUseCase;

    public WalletController(CreateWalletUseCase createWalletUseCase,
                            DebitWalletUseCase debitWalletUseCase,
                            CreditWalletUseCase creditWalletUseCase,
                            FreezeWalletUseCase freezeWalletUseCase,
                            GetWalletUseCase getWalletUseCase) {
        this.createWalletUseCase = createWalletUseCase;
        this.debitWalletUseCase = debitWalletUseCase;
        this.creditWalletUseCase = creditWalletUseCase;
        this.freezeWalletUseCase = freezeWalletUseCase;
        this.getWalletUseCase = getWalletUseCase;
    }

    /** US-01 建立錢包：成功回 201 Created。 */
    @PostMapping
    public ResponseEntity<WalletResponse> create(@RequestBody CreateWalletRequest request) {
        WalletResponse response = WalletResponse.from(createWalletUseCase.create(
                new CreateWalletCommand(request.walletId(), request.currency(), request.initialBalance())));
        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    /** US-02 扣款。 */
    @PostMapping("/{walletId}/debit")
    public ResponseEntity<WalletResponse> debit(@PathVariable String walletId,
                                                @RequestBody DebitWalletRequest request) {
        return ResponseEntity.ok(WalletResponse.from(debitWalletUseCase.debit(
                new DebitWalletCommand(walletId, request.amount(), request.currency()))));
    }

    /** US-03 入帳。 */
    @PostMapping("/{walletId}/credit")
    public ResponseEntity<WalletResponse> credit(@PathVariable String walletId,
                                                 @RequestBody CreditWalletRequest request) {
        return ResponseEntity.ok(WalletResponse.from(creditWalletUseCase.credit(
                new CreditWalletCommand(walletId, request.amount(), request.currency()))));
    }

    /**
     * US-04 凍結錢包。
     * <p><b>刻意不宣告 {@code @RequestBody}</b>：前端 {@code app.js} 呼叫本端點時完全不送 body
     * （只帶 Content-Type 標頭）。若宣告了 {@code @RequestBody}，Spring 會因讀不到 body 而回 400，
     * 前端的凍結功能就直接壞掉（AC-04.4）。
     */
    @PostMapping("/{walletId}/freeze")
    public ResponseEntity<WalletResponse> freeze(@PathVariable String walletId) {
        return ResponseEntity.ok(WalletResponse.from(freezeWalletUseCase.freeze(walletId)));
    }

    /** US-05 查詢錢包狀態。 */
    @GetMapping("/{walletId}")
    public ResponseEntity<WalletResponse> get(@PathVariable String walletId) {
        return ResponseEntity.ok(WalletResponse.from(getWalletUseCase.get(walletId)));
    }
}
