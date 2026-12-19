package com.lsb.listProjectBackend.service.dataset;

import java.io.File;
import java.util.Map;

/**
 * Dataset 來源的內容。
 *
 * @param targetByKey 主鍵 → 爬取目標；all 類型沒有自己的來源，固定為空
 * @param fileByName  file / folder 類型以檔名（不含副檔名）對應檔案，用於 path、fileName、fileSize 欄位
 */
record DatasetSource(Map<String, SourceTarget> targetByKey, Map<String, File> fileByName) {
}
