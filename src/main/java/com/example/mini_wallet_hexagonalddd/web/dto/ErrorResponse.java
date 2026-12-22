package com.example.mini_wallet_hexagonalddd.web.dto;

/**
 * 統一的錯誤回應格式：{@code {"error":"餘額不足"}}。
 * <p>400 / 404 / 500 一律使用本格式，前端測試控制台直接把它印出來。
 */
public record ErrorResponse(String error) {
}
