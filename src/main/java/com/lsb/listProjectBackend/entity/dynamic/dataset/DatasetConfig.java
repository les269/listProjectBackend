package com.lsb.listProjectBackend.entity.dynamic.dataset;

import com.lsb.listProjectBackend.utils.Global;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import com.lsb.listProjectBackend.entity.dynamic.spider.ExtractionCondition;
import lombok.Data;

import java.util.List;

@Data
@JsonIgnoreProperties({ "autoImageDownload", "imageByKey" })
public class DatasetConfig {
    @Enumerated(EnumType.STRING)
    private Global.DatasetConfigType type;
    private String groupName;
    private String filePath;
    private String fileExtension;
    private String folderPath;
    private boolean filing;
    private String filingRegular;
    private List<DatasetField> fieldList;
    private String spiderText;
    /** pagination 類型來源：spider_pagination_data 的 spiderPaginationId，dataId 作為主鍵。 */
    private String spiderPaginationId;
    private String spiderPaginationGroupId;
    /** pagination 類型：從分頁資料讀取詳細頁 URL 的 key 或 JsonPath；空白時改以主鍵執行 Spider。 */
    private String urlKey;
    /** 套用在群組資料上的過濾條件，需全部成立；空白時不過濾。 */
    private List<ExtractionCondition> extractionConditions;
}
