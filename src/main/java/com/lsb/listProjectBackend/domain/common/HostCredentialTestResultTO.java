package com.lsb.listProjectBackend.domain.common;

/**
 * 試打結果。
 *
 * @param success    HTTP 狀態碼小於 400 且不是驗證頁
 * @param challenged 回應是否為驗證頁
 * @param httpStatus HTTP 狀態碼；連線失敗時為 null
 * @param title      回應頁面的標題
 * @param message    連線失敗時的錯誤訊息
 */
public record HostCredentialTestResultTO(boolean success, boolean challenged, Integer httpStatus, String title,
        String message) {
}
