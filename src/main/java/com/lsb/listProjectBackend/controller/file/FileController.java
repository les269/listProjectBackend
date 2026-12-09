package com.lsb.listProjectBackend.controller.file;

import com.lsb.listProjectBackend.domain.file.FileExistReqTO;
import com.lsb.listProjectBackend.domain.file.FileReqTO;
import com.lsb.listProjectBackend.domain.common.ErrorCode;
import com.lsb.listProjectBackend.domain.common.LsbException;
import com.lsb.listProjectBackend.utils.Utils;
import com.sun.jna.platform.FileUtils;

import org.springframework.web.bind.annotation.*;

import java.io.File;
import java.nio.file.Paths;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@RestController
@RequestMapping("/api/file")
public class FileController {

    @PostMapping("/delete")
    public boolean delete(@RequestBody FileReqTO fileRequest) throws Exception {
        File file = new File(fileRequest.path());
        if (fileRequest.path().startsWith("\\\\")) {
            throw new LsbException(ErrorCode.FILE_NOT_LOCAL, "path", fileRequest.path());
        }
        if (file.exists()) {
            FileUtils.getInstance().moveToTrash(file);
            return !file.exists();
        } else {
            throw new LsbException(ErrorCode.FILE_NOT_FOUND, "path", fileRequest.path());
        }
    }

    @PostMapping("/move-to")
    public boolean moveTo(@RequestBody FileReqTO fileRequest) {
        File file = new File(fileRequest.path());
        File moveTo = new File(fileRequest.moveTo());
        if (Utils.isBlank(
                fileRequest.path(), fileRequest.moveTo()) ||
                !file.exists() ||
                !moveTo.exists()) {
            return false;
        }
        return file.renameTo(new File(fileRequest.moveTo() + "\\" + file.getName()));
    }

    @PostMapping("/file-exist")
    public Map<String, Boolean> fileExist(@RequestBody List<FileExistReqTO> fileExistRequestList) {
        if (fileExistRequestList == null || fileExistRequestList.isEmpty()) {
            return Collections.emptyMap();
        }
        return fileExistRequestList.stream()
                .distinct() // 去除重複的 FileExistRequest（假設 equals/hashCode 已正確實現）
                .collect(Collectors.toMap(
                        FileExistReqTO::name,
                        req -> Paths.get(req.path()).toFile().exists(),
                        (a, b) -> a));
    }

    @PostMapping("/open-file")
    public boolean openHGame(@RequestBody FileReqTO request) throws Exception {
        File directory = new File(request.path());
        if (directory.isDirectory()) {
            Runtime.getRuntime().exec(new String[] { "explorer", "/n,", directory.getAbsolutePath() });
            return true;
        }
        return false;
    }
}
