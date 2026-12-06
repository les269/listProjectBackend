package com.lsb.listProjectBackend.domain.spider;

import java.util.Map;

/**
 * 分頁參數組合預覽的一組結果。
 *
 * @param params   本組參數值，依 seq 排序
 * @param groupId  套用 groupIdTemplate 後的結果
 * @param startUrl 套用 startUrl 範本後的結果
 */
public record SpiderPaginationParamPreviewTO(Map<String, Object> params, String groupId, String startUrl) {
}
