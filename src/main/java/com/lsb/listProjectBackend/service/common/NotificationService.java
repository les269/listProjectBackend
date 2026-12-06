package com.lsb.listProjectBackend.service.common;

import com.lsb.listProjectBackend.domain.common.NotificationCreateTO;
import com.lsb.listProjectBackend.domain.common.NotificationTO;

import java.time.LocalDateTime;
import java.util.List;

public interface NotificationService {

    /** 依 updated_time 由新到舊，最多 {@code Global.NOTIFICATION_LIST_LIMIT} 筆。 */
    List<NotificationTO> getAll();

    long getUnreadCount();

    /**
     * 寫入事件並推播給前端。dedupKey 已存在時合併為同一筆：次數加 1、改回未讀，並以這次內容覆蓋。
     *
     * @return 新增或更新後的通知
     */
    NotificationTO notify(NotificationCreateTO event);

    /** 指定通知標為已讀，次數歸 0；已讀的通知不受影響。 */
    void read(List<String> notificationIds);

    /** 將 updated_time 不晚於 before 的未讀通知標為已讀；before 為 null 時使用目前時間。 */
    void readAll(LocalDateTime before);
}
