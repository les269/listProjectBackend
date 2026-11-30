package com.lsb.listProjectBackend.entity.dynamic.dataset;

import com.lsb.listProjectBackend.utils.Global;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import lombok.Data;

import java.util.List;

@Data
public class GroupDatasetConfig {
    private String byKey;
    private String imageSaveFolder;
    private boolean autoImageDownload;
    private String imageByKey;
    @Enumerated(EnumType.STRING)
    private Global.GroupDatasetConfigType type;
    private List<GroupDatasetSpider> groupDatasetSpiderList;
    private List<GroupDatasetField> groupDatasetFieldList;
    private List<GroupDatasetApi> groupDatasetApiList;
    /** 同群組所有 Dataset 共用的自訂欄位，先於各 Dataset 的 fieldList 套用。 */
    private List<DatasetField> commonFieldList;
}
