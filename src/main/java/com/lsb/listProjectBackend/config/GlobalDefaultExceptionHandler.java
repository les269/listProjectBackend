package com.lsb.listProjectBackend.config;

import com.lsb.listProjectBackend.domain.common.ErrorCode;
import com.lsb.listProjectBackend.domain.common.LsbException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ExceptionHandler;

import java.util.Collections;

@Slf4j
@ControllerAdvice
public class GlobalDefaultExceptionHandler {

    /** 回傳 RFC 9457 ProblemDetail，擴充欄位 code、args 供前端翻譯。 */
    @ExceptionHandler(LsbException.class)
    public ProblemDetail lsbErrorHandler(LsbException ex) {
        log.warn("LsbException [{} {}]: {}", ex.getStatus(), ex.getErrorCode(), ex.getMessage(), ex);
        ProblemDetail problemDetail = ProblemDetail.forStatusAndDetail(ex.getStatus(), ex.getMessage());
        problemDetail.setProperty("code", ex.getErrorCode().name());
        problemDetail.setProperty("args", ex.getArgs());
        return problemDetail;
    }

    /** 工具類與底層驗證拋出的 IllegalArgumentException 視為請求內容錯誤，統一回 400 INVALID_ARGUMENT。 */
    @ExceptionHandler(IllegalArgumentException.class)
    public ProblemDetail illegalArgumentHandler(IllegalArgumentException ex) {
        // detail 可能為 null，Map.of 不接受
        return lsbErrorHandler(new LsbException(ErrorCode.INVALID_ARGUMENT,
                Collections.singletonMap("detail", ex.getMessage()), ex));
    }
}
