package com.lsb.listProjectBackend.entity.dynamic.spider;

import java.util.List;

import com.fasterxml.jackson.annotation.JsonSetter;
import com.fasterxml.jackson.annotation.Nulls;
import com.lsb.listProjectBackend.utils.Global;

import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import lombok.Data;

@Data
public class SpiderPaginationConfig {
    private String groupIdTemplate;
    // extractionRuleList 中任一規則的 key，其輸出為每頁的項目列表（非陣列的單一值或物件視為一筆）
    private String itemRuleKey;
    // 相對於單一項目的 key 或 JSONPath；空白時以項目本身（需為單一值）作為 dataId
    private String itemIdPath;
    private List<ParamSetting> paramSettings;
    private String startUrl;
    private String nextPageUrlKey; // 當資料為空時即終止
    @Enumerated(EnumType.STRING)
    private Global.ExtractionRuleMode extractionRuleMode;
    private List<ExtractionRule> extractionRuleList;
    private UpdateControl updateControl;
    private Long requestIntervalMs;
    // false 時，同步移除成功抓取的參數組中已不存在的資料；省略或傳入 null 時保留預設值。
    @JsonSetter(nulls = Nulls.SKIP)
    private boolean retainHistory = true;
}
