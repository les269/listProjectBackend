package com.lsb.listProjectBackend.domain.common;

import org.springframework.http.HttpStatus;

import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * 應用程式統一業務例外，由 {@code GlobalDefaultExceptionHandler} 轉為 ProblemDetail 回傳。
 * <p>
 * 使用方式：
 *
 * <pre>
 * // 狀態碼由 ErrorCode 決定
 * throw new LsbException(ErrorCode.CHALLENGE_REQUIRED, Map.of("host", host, "url", url));
 *
 * // 包裝底層例外（保留 stack trace）
 * throw new LsbException(errorCode, Map.of("id", id), e);
 * </pre>
 *
 * 只帶字串訊息的建構子為舊寫法，代碼固定為 {@link ErrorCode#GENERIC}，逐步改用 ErrorCode。
 */
public class LsbException extends RuntimeException {

    private final ErrorCode errorCode;
    private final Map<String, Object> args;
    private final HttpStatus status;

    public LsbException(ErrorCode errorCode) {
        this(errorCode, Map.of(), null);
    }

    /** 只有一個參數時使用；值可以是 null（Map.of 不接受 null）。 */
    public LsbException(ErrorCode errorCode, String argName, Object argValue) {
        this(errorCode, Collections.singletonMap(argName, argValue), null);
    }

    public LsbException(ErrorCode errorCode, Map<String, ?> args) {
        this(errorCode, args, null);
    }

    public LsbException(ErrorCode errorCode, Map<String, ?> args, Throwable cause) {
        super(formatMessage(errorCode.getDefaultMessage(), args), cause);
        this.errorCode = errorCode;
        // 參數值允許 null，且保留順序，不用 Map.copyOf
        this.args = Collections.unmodifiableMap(new LinkedHashMap<>(args));
        this.status = errorCode.getStatus();
    }

    /** 舊寫法，預設 400 Bad Request。 */
    @Deprecated
    public LsbException(String message) {
        this(message, null, HttpStatus.BAD_REQUEST);
    }

    /** 舊寫法，指定 HTTP 狀態碼。 */
    @Deprecated
    public LsbException(String message, HttpStatus status) {
        this(message, null, status);
    }

    /** 舊寫法，包裝底層例外，預設 400 Bad Request。 */
    @Deprecated
    public LsbException(String message, Throwable cause) {
        this(message, cause, HttpStatus.BAD_REQUEST);
    }

    /** 舊寫法，包裝底層例外並指定 HTTP 狀態碼。 */
    @Deprecated
    public LsbException(String message, Throwable cause, HttpStatus status) {
        super(message, cause);
        this.errorCode = ErrorCode.GENERIC;
        this.args = message == null ? Map.of() : Map.of("detail", message);
        this.status = status;
    }

    public ErrorCode getErrorCode() {
        return errorCode;
    }

    public Map<String, Object> getArgs() {
        return args;
    }

    public HttpStatus getStatus() {
        return status;
    }

    private static String formatMessage(String template, Map<String, ?> args) {
        String message = template;
        for (var entry : args.entrySet()) {
            // 集合在預設訊息中以「、」串接；args 本身仍保留陣列，由前端依語系組字串
            String value = entry.getValue() instanceof Collection<?> collection
                    ? collection.stream().map(String::valueOf).collect(Collectors.joining("、"))
                    : String.valueOf(entry.getValue());
            message = message.replace("{" + entry.getKey() + "}", value);
        }
        return message;
    }
}
