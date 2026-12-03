package com.lsb.listProjectBackend.controller.schedule;

import com.lsb.listProjectBackend.domain.schedule.LocalScheduledTaskLogTO;
import com.lsb.listProjectBackend.domain.schedule.LocalScheduledTaskTO;
import com.lsb.listProjectBackend.domain.schedule.LocalSchedulePreviewReqTO;
import com.lsb.listProjectBackend.domain.schedule.LocalSchedulePreviewTO;
import com.lsb.listProjectBackend.service.schedule.LocalScheduledTaskService;
import com.lsb.listProjectBackend.utils.Global;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.CrossOrigin;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@CrossOrigin("*")
@RestController
@RequestMapping("/api/local-scheduled-task")
@RequiredArgsConstructor
public class LocalScheduledTaskController {
    private final LocalScheduledTaskService localScheduledTaskService;

    @GetMapping("/all")
    public List<LocalScheduledTaskTO> getAll() {
        return localScheduledTaskService.getAll();
    }

    @GetMapping("")
    public LocalScheduledTaskTO getById(@RequestParam("taskId") String taskId) {
        return localScheduledTaskService.getById(taskId);
    }

    @GetMapping("/by-target")
    public List<LocalScheduledTaskTO> getByTarget(@RequestParam("taskType") Global.LocalScheduledTaskType taskType,
            @RequestParam(value = "targetId", required = false) String targetId) {
        return localScheduledTaskService.getByTarget(taskType, targetId);
    }

    @PostMapping("/update")
    public LocalScheduledTaskTO update(@RequestBody LocalScheduledTaskTO req) {
        return localScheduledTaskService.update(req);
    }

    @DeleteMapping("/delete")
    public void delete(@RequestParam("taskId") String taskId) {
        localScheduledTaskService.delete(taskId);
    }

    @PostMapping("/run")
    public void run(@RequestParam("taskId") String taskId) {
        localScheduledTaskService.run(taskId);
    }

    @GetMapping("/logs")
    public List<LocalScheduledTaskLogTO> getLogs(@RequestParam("taskId") String taskId,
            @RequestParam(value = "limit", required = false) Integer limit) {
        return localScheduledTaskService.getLogs(taskId, limit);
    }

    @PostMapping("/schedule/preview")
    public LocalSchedulePreviewTO previewSchedule(@RequestBody LocalSchedulePreviewReqTO req) {
        return localScheduledTaskService.previewSchedule(req);
    }
}
