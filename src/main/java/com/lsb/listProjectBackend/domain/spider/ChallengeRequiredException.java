package com.lsb.listProjectBackend.domain.spider;

import com.lsb.listProjectBackend.domain.common.ErrorCode;
import com.lsb.listProjectBackend.domain.common.LsbException;
import com.lsb.listProjectBackend.domain.common.NotificationCreateTO;
import com.lsb.listProjectBackend.utils.Global;

import java.util.Map;

/** 請求被網站的驗證頁擋下，需要使用者更新該 host 的憑證。 */
public class ChallengeRequiredException extends LsbException {
    private final String host;
    private final String url;

    public ChallengeRequiredException(String host, String url) {
        super(ErrorCode.CHALLENGE_REQUIRED, Map.of("host", host, "url", url));
        this.host = host;
        this.url = url;
    }

    public String getHost() {
        return host;
    }

    public String getUrl() {
        return url;
    }

    /** 同一個 host 的驗證通知合併為一筆。 */
    public NotificationCreateTO toNotification() {
        var type = Global.NotificationType.CHALLENGE_REQUIRED;
        return new NotificationCreateTO(type, Global.NotificationSeverity.WARN, getMessage(),
                Map.of("host", host, "url", url), type.name() + ":" + host);
    }
}
