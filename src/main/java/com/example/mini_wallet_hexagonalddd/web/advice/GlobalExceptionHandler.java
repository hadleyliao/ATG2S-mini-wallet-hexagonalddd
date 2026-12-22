package com.example.mini_wallet_hexagonalddd.web.advice;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import com.example.mini_wallet_hexagonalddd.domain.exception.WalletDomainException;
import com.example.mini_wallet_hexagonalddd.domain.exception.WalletNotFoundException;
import com.example.mini_wallet_hexagonalddd.web.dto.ErrorResponse;

/**
 * 全域例外轉譯：把領域例外集中翻成 HTTP 狀態碼與統一的 JSON 錯誤格式。
 * <p>核心層只負責拋出語意明確的領域例外、完全不認識 HTTP；狀態碼的決定全部在這裡。
 * 對照三層式 MVC：MVC 版把 {@code @ExceptionHandler} 寫在 Controller 內，
 * 而且只分得出 {@code IllegalArgumentException} 與 {@code IllegalStateException}，
 * 「查無資料」和「參數錯誤」一律回 400，呼叫端無從分辨。
 */
@RestControllerAdvice
public class GlobalExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    /** 查無錢包 → 404。本專案唯一對應 404 的例外（AC-04.3 / AC-05.2）。 */
    @ExceptionHandler(WalletNotFoundException.class)
    public ResponseEntity<ErrorResponse> handleNotFound(WalletNotFoundException ex) {
        return ResponseEntity.status(HttpStatus.NOT_FOUND).body(new ErrorResponse(ex.getMessage()));
    }

    /**
     * 其餘所有領域例外 → 400。
     * <p>只要攔父型別就涵蓋金額不合法、幣別不符、餘額不足、已凍結、重複凍結、重複建立等情境；
     * Spring 會優先選用上面更具體的 WalletNotFoundException 處理方法。
     */
    @ExceptionHandler(WalletDomainException.class)
    public ResponseEntity<ErrorResponse> handleDomain(WalletDomainException ex) {
        return ResponseEntity.badRequest().body(new ErrorResponse(ex.getMessage()));
    }

    /** 併發建立造成主鍵衝突 → 400（design.md §5 第 4 項），不可外洩成 500。 */
    @ExceptionHandler(DataIntegrityViolationException.class)
    public ResponseEntity<ErrorResponse> handleDuplicate(DataIntegrityViolationException ex) {
        log.warn("資料完整性違反，視為重複建立: {}", ex.getMostSpecificCause().getMessage());
        return ResponseEntity.badRequest().body(new ErrorResponse("錢包已存在"));
    }

    /** request body 不是合法 JSON、或型別對不上 → 400，而不是 Spring 預設的錯誤結構。 */
    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<ErrorResponse> handleUnreadable(HttpMessageNotReadableException ex) {
        return ResponseEntity.badRequest().body(new ErrorResponse("請求格式不正確"));
    }

    /**
     * 非預期系統錯誤（MSSQL 斷線、逾時等）→ 500，對外只給一句話。
     * <p>堆疊與 SQL 只寫進伺服器日誌，絕不回傳給呼叫端（design.md §5 第 7 項）。
     * <p>刻意攔 {@code RuntimeException} 而非 {@code Exception}：Spring MVC 自己的
     * 405 / 415 等例外屬於受檢的 ServletException，攔了會把它們通通變成 500。
     */
    @ExceptionHandler(RuntimeException.class)
    public ResponseEntity<ErrorResponse> handleUnexpected(RuntimeException ex) {
        log.error("非預期錯誤", ex);
        return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                .body(new ErrorResponse("系統忙碌中，請稍後再試"));
    }
}
