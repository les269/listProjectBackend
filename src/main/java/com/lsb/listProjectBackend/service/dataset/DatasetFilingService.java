package com.lsb.listProjectBackend.service.dataset;

import com.lsb.listProjectBackend.entity.dynamic.dataset.DatasetConfig;
import com.lsb.listProjectBackend.utils.Global;
import com.lsb.listProjectBackend.utils.Utils;
import com.sun.jna.platform.FileUtils;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.io.File;
import java.io.IOException;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Dataset 的歸檔：依 filingRegular 把檔案移進同名資料夾，只操作檔案系統。 */
@Slf4j
@Service
public class DatasetFilingService {

    public void doFiling(DatasetConfig datasetConfig) {
        boolean filing = datasetConfig.isFiling();
        String filingRegular = datasetConfig.getFilingRegular();
        String pathString = switch (datasetConfig.getType()) {
            case Global.DatasetConfigType.file -> datasetConfig.getFilePath();
            case Global.DatasetConfigType.folder -> datasetConfig.getFolderPath();
            case text, pagination, all -> "";
        };
        if (!filing || Utils.isBlank(pathString, filingRegular)) {
            return;
        }
        File path = new File(pathString);
        if (!path.exists()) {
            return;
        }
        Pattern filingRegularPattern = Pattern.compile(datasetConfig.getFilingRegular());
        List<File> files = Arrays.stream(Objects.requireNonNull(
                path.listFiles(file -> shouldIncludeConfigFile(file, datasetConfig)))).toList();
        for (File file : files) {
            var fileName = file.getName();
            Matcher matcher = filingRegularPattern.matcher(fileName);
            if (matcher.find()) {
                new File(path + "\\" + matcher.group()).mkdir();
                file.renameTo(new File(path + "\\" + matcher.group() + "\\" + file.getName()));
            }
        }
        if (datasetConfig.isFilingTrashEmptyFolder()) {
            trashEmptyFilingFolders(path);
        }
    }

    /**
     * 將歸檔目錄第一層的空資料夾移到垃圾桶。網路路徑沒有垃圾桶（會直接刪除），因此略過；
     * 移動失敗只記錄警告，不影響刷新。
     */
    private void trashEmptyFilingFolders(File path) {
        if (path.getPath().startsWith("\\\\")) {
            return;
        }
        List<File> emptyFolders = Utils.findEmptySubfolders(path);
        if (emptyFolders.isEmpty()) {
            return;
        }
        try {
            FileUtils.getInstance().moveToTrash(emptyFolders.toArray(File[]::new));
            log.info("已將 {} 個空歸檔資料夾移到垃圾桶: {}", emptyFolders.size(), emptyFolders);
        } catch (IOException e) {
            log.warn("空歸檔資料夾移到垃圾桶失敗: {}", emptyFolders, e);
        }
    }

    private static boolean shouldIncludeConfigFile(File file, DatasetConfig config) {
        return switch (config.getType()) {
            case file -> {
                if (file.isFile()) {
                    if (Utils.isNotBlank(config.getFileExtension())) {
                        yield Utils.checkFileExtension(file, config.getFileExtension());
                    }
                    yield true;
                }
                yield false;
            }
            case folder -> file.isDirectory();
            default -> false;
        };
    }
}
