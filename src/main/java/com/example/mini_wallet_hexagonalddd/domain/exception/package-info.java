/**
 * 領域例外（語意明確的業務違規）。
 * <p>本層只表達「發生了什麼業務問題」，不認識 HTTP 狀態碼；
 * 狀態碼轉譯由 web.advice 的全域例外處理器負責。
 */
package com.example.mini_wallet_hexagonalddd.domain.exception;
