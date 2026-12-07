package com.lsb.listProjectBackend.domain.spider;

import java.time.LocalDateTime;
import java.util.Map;

/**
 * 分頁參數組合預覽的一組結果。
 *
 * @param params          本組參數值，依 seq 排序
 * @param groupId         套用 groupIdTemplate 後的結果
 * @param startUrl        套用 startUrl 範本後的結果
 * @param lastSuccessTime 此群組既有資料的上次成功時間；新群組或上次失敗時為 null
 * @param willUpdate      不強制執行（force=false）時，此組是否會依更新控制執行
 * @param nextUpdateTime  下次可以更新的時間（lastSuccessTime + 更新間隔，已到期時為過去的時間）；
 *                        每次都會更新（新群組、上次失敗、沒有間隔）或已不會再更新（超過截止時間）時為 null
 */
public record SpiderPaginationParamPreviewTO(Map<String, Object> params, String groupId, String startUrl,
        LocalDateTime lastSuccessTime, boolean willUpdate, LocalDateTime nextUpdateTime) {
}
