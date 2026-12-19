package com.lsb.listProjectBackend.controller.dataset;

import com.lsb.listProjectBackend.domain.dataset.DatasetDataTO;
import com.lsb.listProjectBackend.domain.dataset.DatasetQuickRefreshTO;
import com.lsb.listProjectBackend.domain.dataset.DatasetTO;
import com.lsb.listProjectBackend.domain.spider.SpiderJobTO;
import com.lsb.listProjectBackend.service.dataset.DatasetService;
import com.lsb.listProjectBackend.service.spider.SpiderJobLaunchService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/dataset")
@RequiredArgsConstructor
public class DatasetController {
    private final DatasetService datasetService;
    private final SpiderJobLaunchService spiderJobLaunchService;

    @GetMapping("/get")
    DatasetTO getDataset(@RequestParam("name") String name) {
        return datasetService.getDataset(name);
    }

    @GetMapping("/get-data")
    DatasetDataTO getDatasetDataByName(@RequestParam("name") String name) {
        return datasetService.getDatasetDataByName(name);
    }

    @GetMapping("/exist")
    boolean existDataset(@RequestParam("name") String name) {
        return datasetService.existDataset(name);
    }

    @GetMapping("/all")
    List<DatasetTO> getAllDataset() {
        return datasetService.getAllDataset();
    }

    @PostMapping("/update")
    void updateDataset(@RequestBody DatasetTO req) {
        datasetService.updateDataset(req);
    }

    @DeleteMapping("/delete")
    void deleteDataset(@RequestParam("name") String name) {
        datasetService.deleteDataset(name);
    }

    /** 送出背景任務後立即回傳；此 dataset 已被進行中的任務鎖住時回傳 409。 */
    @GetMapping("/refresh")
    SpiderJobTO refreshData(@RequestParam("name") String name,
            @RequestParam(value = "force", defaultValue = "false") boolean force) {
        return spiderJobLaunchService.launchDatasetRefresh(name, force);
    }

    @GetMapping("/group")
    List<DatasetTO> getDatasetListByGroup(@RequestParam("groupName") String groupName) {
        return datasetService.getDatasetListByGroup(groupName);
    }

    /** 送出背景任務後立即回傳；會鎖住群組與所有綁定此群組的 dataset。 */
    @GetMapping("/group/refresh")
    SpiderJobTO refreshDataByGroup(@RequestParam("groupName") String groupName,
            @RequestParam(value = "force", defaultValue = "false") boolean force) {
        return spiderJobLaunchService.launchDatasetGroupRefresh(groupName, force);
    }

    /** 每個 dataset 各一個背景任務；任何一個被鎖住時整批不送出並回傳 409。 */
    @PostMapping("/name-list/refresh")
    List<SpiderJobTO> refreshDataByNameList(@RequestBody List<String> nameList,
            @RequestParam(value = "force", defaultValue = "false") boolean force) {
        return spiderJobLaunchService.launchDatasetListRefresh(nameList, force);
    }

    @PostMapping("/name-list/get-data")
    List<DatasetDataTO> getDatasetDataByNameList(@RequestBody List<String> nameList)  {
        return datasetService.getDatasetDataByNameList(nameList.stream().distinct().toList());
    }

    @PostMapping("/quick-refresh")
    Map<String,Object> quickRefresh(@RequestBody DatasetQuickRefreshTO to) throws Exception {
        return datasetService.quickRefresh(to);
    }
}
