package com.flow.one.dto;

import java.time.Instant;

/**
 * 統一的 API 回應包裝格式。
 *
 * @param <T> 回應資料型別
 * @param success 請求是否成功
 * @param data 回應資料內容；失敗時為 {@code null}
 * @param message 補充訊息或錯誤說明
 * @param timestamp 回應產生時間（UTC）
 */
public record ApiResponse<T>(
        boolean success,
        T data,
        String message,
        Instant timestamp) {

    /**
     * 建立成功回應。
     *
     * @param <T> 回應資料型別
     * @param data 回應資料
     * @return 成功的 {@link ApiResponse}
     */
    public static <T> ApiResponse<T> ok(T data) {
        return new ApiResponse<>(true, data, null, Instant.now());
    }

    /**
     * 建立附帶訊息的成功回應。
     *
     * @param <T> 回應資料型別
     * @param data 回應資料
     * @param message 補充訊息
     * @return 成功的 {@link ApiResponse}
     */
    public static <T> ApiResponse<T> ok(T data, String message) {
        return new ApiResponse<>(true, data, message, Instant.now());
    }

    /**
     * 建立失敗回應。
     *
     * @param <T> 回應資料型別
     * @param message 錯誤說明
     * @return 失敗的 {@link ApiResponse}
     */
    public static <T> ApiResponse<T> error(String message) {
        return new ApiResponse<>(false, null, message, Instant.now());
    }
}
