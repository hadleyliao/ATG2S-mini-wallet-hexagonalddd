package com.example.mini_wallet_hexagonalddd.web.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.time.LocalDateTime;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import com.example.mini_wallet_hexagonalddd.domain.exception.InsufficientBalanceException;
import com.example.mini_wallet_hexagonalddd.domain.exception.WalletNotFoundException;
import com.example.mini_wallet_hexagonalddd.domain.model.WalletStatus;
import com.example.mini_wallet_hexagonalddd.domain.port.in.CreateWalletUseCase;
import com.example.mini_wallet_hexagonalddd.domain.port.in.CreditWalletUseCase;
import com.example.mini_wallet_hexagonalddd.domain.port.in.DebitWalletCommand;
import com.example.mini_wallet_hexagonalddd.domain.port.in.DebitWalletUseCase;
import com.example.mini_wallet_hexagonalddd.domain.port.in.FreezeWalletUseCase;
import com.example.mini_wallet_hexagonalddd.domain.port.in.GetWalletUseCase;
import com.example.mini_wallet_hexagonalddd.domain.port.in.WalletResult;

/**
 * Web 層測試：只啟動 MVC 切片，五個用例全部以 mock 取代，不碰資料庫。
 * <p>驗證重點是 HTTP 契約——狀態碼、JSON 欄位、錯誤格式，以及
 * 「Request DTO 有沒有被正確轉成 Command」（轉換鏈②）。
 */
@WebMvcTest(WalletController.class)
@DisplayName("錢包 REST 端點")
class WalletControllerTest {

    private static final String WALLET_ID = "W001";
    private static final String BASE = "/api/wallets";

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private CreateWalletUseCase createWalletUseCase;
    @MockitoBean
    private DebitWalletUseCase debitWalletUseCase;
    @MockitoBean
    private CreditWalletUseCase creditWalletUseCase;
    @MockitoBean
    private FreezeWalletUseCase freezeWalletUseCase;
    @MockitoBean
    private GetWalletUseCase getWalletUseCase;

    private static WalletResult result(BigDecimal balance, WalletStatus status) {
        return new WalletResult(WALLET_ID, "TWD", balance, status, LocalDateTime.of(2026, 12, 21, 15, 30, 0));
    }

    @Test
    @DisplayName("AC-01.1 POST /api/wallets 建立成功回 201 與完整欄位")
    void 建立錢包() throws Exception {
        when(createWalletUseCase.create(any())).thenReturn(result(new BigDecimal("1000.00"), WalletStatus.ACTIVE));

        mockMvc.perform(post(BASE)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"walletId\":\"W001\",\"currency\":\"TWD\",\"initialBalance\":1000}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.walletId").value(WALLET_ID))
                .andExpect(jsonPath("$.currency").value("TWD"))
                .andExpect(jsonPath("$.balance").value(1000.00))
                .andExpect(jsonPath("$.status").value("ACTIVE"))
                .andExpect(jsonPath("$.updatedAt").value("2026-12-21T15:30:00"));
    }

    @Test
    @DisplayName("AC-02.1 POST /{id}/debit 扣款成功回 200，且 Request DTO 被正確轉成 Command（轉換鏈②）")
    void 扣款並驗證二轉() throws Exception {
        when(debitWalletUseCase.debit(any())).thenReturn(result(new BigDecimal("899.50"), WalletStatus.ACTIVE));

        mockMvc.perform(post(BASE + "/{id}/debit", WALLET_ID)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"currency\":\"TWD\",\"amount\":100.50}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.balance").value(899.50));

        ArgumentCaptor<DebitWalletCommand> captor = ArgumentCaptor.forClass(DebitWalletCommand.class);
        verify(debitWalletUseCase).debit(captor.capture());
        DebitWalletCommand command = captor.getValue();
        assertThat(command.walletId()).isEqualTo(WALLET_ID);
        assertThat(command.amount()).isEqualByComparingTo("100.50");
        assertThat(command.currency()).isEqualTo("TWD");
    }

    @Test
    @DisplayName("AC-03.1 POST /{id}/credit 入帳成功回 200")
    void 入帳() throws Exception {
        when(creditWalletUseCase.credit(any())).thenReturn(result(new BigDecimal("1250.25"), WalletStatus.ACTIVE));

        mockMvc.perform(post(BASE + "/{id}/credit", WALLET_ID)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"currency\":\"TWD\",\"amount\":250.25}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.balance").value(1250.25));
    }

    @Test
    @DisplayName("AC-04.4 POST /{id}/freeze 完全不送 request body 也要成功（前端就是這樣呼叫的）")
    void 凍結不送body() throws Exception {
        when(freezeWalletUseCase.freeze(WALLET_ID)).thenReturn(result(new BigDecimal("1000.00"), WalletStatus.FROZEN));

        mockMvc.perform(post(BASE + "/{id}/freeze", WALLET_ID)
                        .contentType(MediaType.APPLICATION_JSON))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("FROZEN"))
                .andExpect(jsonPath("$.balance").value(1000.00));
    }

    @Test
    @DisplayName("AC-05.1 GET /{id} 查詢成功回 200，狀態以字串輸出")
    void 查詢錢包() throws Exception {
        when(getWalletUseCase.get(WALLET_ID)).thenReturn(result(new BigDecimal("1000.00"), WalletStatus.ACTIVE));

        mockMvc.perform(get(BASE + "/{id}", WALLET_ID))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ACTIVE"))
                .andExpect(jsonPath("$.updatedAt").value("2026-12-21T15:30:00"));
    }

    @Test
    @DisplayName("AC-05.2 查無錢包回 404 與 {\"error\":...}")
    void 查無錢包回404() throws Exception {
        when(getWalletUseCase.get("W404")).thenThrow(new WalletNotFoundException("找不到錢包: W404"));

        mockMvc.perform(get(BASE + "/{id}", "W404"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error").value("找不到錢包: W404"));
    }

    @Test
    @DisplayName("AC-02.5 領域例外回 400 並保留原始業務訊息")
    void 領域例外回400() throws Exception {
        when(debitWalletUseCase.debit(any())).thenThrow(new InsufficientBalanceException("餘額不足"));

        mockMvc.perform(post(BASE + "/{id}/debit", WALLET_ID)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"currency\":\"TWD\",\"amount\":99999}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("餘額不足"));
    }

    @Test
    @DisplayName("request body 不是合法 JSON 時回 400，而非 Spring 預設錯誤結構")
    void 格式錯誤回400() throws Exception {
        mockMvc.perform(post(BASE + "/{id}/debit", WALLET_ID)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{ this is not json }"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("請求格式不正確"));
    }

    @Test
    @DisplayName("非預期錯誤回 500，且不外洩堆疊與 SQL")
    void 非預期錯誤回500() throws Exception {
        when(getWalletUseCase.get(WALLET_ID))
                .thenThrow(new RuntimeException("Connection refused: select * from dbo.wallets"));

        MvcResult mvcResult = mockMvc.perform(get(BASE + "/{id}", WALLET_ID))
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.error").value("系統忙碌中，請稍後再試"))
                .andReturn();

        String body = mvcResult.getResponse().getContentAsString();
        assertThat(body).doesNotContain("select", "dbo.wallets", "Exception", "at com.example");
    }

    @Test
    @DisplayName("方法不支援時維持 405，不會被 500 的攔截器吃掉")
    void 方法不支援維持405() throws Exception {
        mockMvc.perform(get(BASE + "/{id}/debit", WALLET_ID))
                .andExpect(status().isMethodNotAllowed());
    }

    @Test
    @DisplayName("回應 Content-Type 為 application/json")
    void 回應為JSON() throws Exception {
        when(getWalletUseCase.get(WALLET_ID)).thenReturn(result(new BigDecimal("1.00"), WalletStatus.ACTIVE));

        mockMvc.perform(get(BASE + "/{id}", WALLET_ID))
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON));
    }

    @Test
    @DisplayName("回應的 balance 一律以 2 位小數輸出：1099.500 → 1099.50（不四捨五入，捨的是尾零）")
    void 回應小數位統一為2位() throws Exception {
        // 1200.00 - 100.500 在 BigDecimal 下會得到 scale=3 的 1099.500，
        // 但 HTTP 契約與 DB 欄位 numeric(19,2) 都是 2 位。
        when(debitWalletUseCase.debit(any())).thenReturn(result(new BigDecimal("1099.500"), WalletStatus.ACTIVE));

        MvcResult mvcResult = mockMvc.perform(post(BASE + "/{id}/debit", WALLET_ID)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"currency\":\"TWD\",\"amount\":100.500}"))
                .andExpect(status().isOk())
                .andReturn();

        assertThat(mvcResult.getResponse().getContentAsString())
                .contains("\"balance\":1099.50,\"status\"");
    }

    @Test
    @DisplayName("回應的 balance 一律以 2 位小數輸出：1000 → 1000.00")
    void 回應整數餘額補滿2位() throws Exception {
        // 建立錢包時 initialBalance 是直接從 JSON 解出來的（scale=0），
        // 沒經過 DB 往返，若不處理會回 "balance":1000。
        when(createWalletUseCase.create(any())).thenReturn(result(new BigDecimal("1000"), WalletStatus.ACTIVE));

        MvcResult mvcResult = mockMvc.perform(post(BASE)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"walletId\":\"W001\",\"currency\":\"TWD\",\"initialBalance\":1000}"))
                .andExpect(status().isCreated())
                .andReturn();

        assertThat(mvcResult.getResponse().getContentAsString())
                .contains("\"balance\":1000.00,\"status\"");
    }
}
