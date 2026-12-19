package com.lsb.listProjectBackend.controller.dataset;

import com.lsb.listProjectBackend.domain.dataset.GroupDatasetTO;
import com.lsb.listProjectBackend.domain.spider.SpiderJobTO;
import com.lsb.listProjectBackend.service.dataset.GroupDatasetService;
import com.lsb.listProjectBackend.service.spider.SpiderJobLaunchService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/group-dataset")
@RequiredArgsConstructor
public class GroupDatasetController {
    private final GroupDatasetService groupDatasetService;
    private final SpiderJobLaunchService spiderJobLaunchService;

    @GetMapping("/get")
    GroupDatasetTO getGroupDataset(@RequestParam("groupName") String groupName) {
        return groupDatasetService.getGroupDataset(groupName);
    }

    @GetMapping("/exist")
    boolean existGroupDataset(@RequestParam("groupName") String groupName) {
        return groupDatasetService.existGroupDataset(groupName);
    }

    @GetMapping("/all")
    List<GroupDatasetTO> getAllGroupDataset() {
        return groupDatasetService.getAllGroupDataset();
    }

    @PostMapping("/update")
    void updateGroupDataset(@RequestBody GroupDatasetTO req) {
        groupDatasetService.updateGroupDataset(req);
    }


    @DeleteMapping("/delete")
    void deleteGroupDataset(@RequestParam("groupName") String groupName) {
        groupDatasetService.deleteGroupDataset(groupName);
    }
    /** 送出背景任務後立即回傳；會鎖住群組與所有綁定此群組的 dataset。 */
    @GetMapping("/refresh")
    SpiderJobTO refreshGroupDataset(@RequestParam("groupName") String groupName,
            @RequestParam(value = "force", defaultValue = "false") boolean force) {
        return spiderJobLaunchService.launchGroupDatasetRefresh(groupName, force);
    }
}
