package com.lsb.listProjectBackend.entity.dynamic.dataset;

import com.lsb.listProjectBackend.utils.Global;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import com.lsb.listProjectBackend.entity.dynamic.spider.ExtractionCondition;
import lombok.Data;

import java.util.List;

@Data
@JsonIgnoreProperties({"autoImageDownload", "imageByKey"})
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
    private String scrapyText;
    private String scrapyPagination;
    /** 套用在群組資料上的過濾條件，需全部成立；空白時不過濾。 */
    private List<ExtractionCondition> extractionConditions;
}
