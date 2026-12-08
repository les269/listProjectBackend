package com.lsb.listProjectBackend.controller.spider;

import com.lsb.listProjectBackend.domain.spider.SpiderItemTO;
import com.lsb.listProjectBackend.domain.spider.SpiderJobTO;
import com.lsb.listProjectBackend.domain.spider.SpiderReqTO;
import com.lsb.listProjectBackend.service.spider.SpiderJobLaunchService;
import com.lsb.listProjectBackend.service.spider.SpiderService;
import lombok.RequiredArgsConstructor;

import org.springframework.web.bind.annotation.CrossOrigin;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@CrossOrigin("*")
@RestController
@RequestMapping("/api/spider")
@RequiredArgsConstructor
public class SpiderController {
    private final SpiderService spiderService;
    private final SpiderJobLaunchService spiderJobLaunchService;

    /** 送出背景任務後立即回傳；同一個 spiderPaginationId 已有進行中的任務時回傳 409。 */
    @PostMapping("/execute-pagination")
    public SpiderJobTO executePagination(
            @RequestParam("spiderPaginationId") String spiderPaginationId,
            @RequestParam(value = "force", defaultValue = "false") boolean force,
            @RequestParam(value = "groupId", required = false) String groupId) {
        return spiderJobLaunchService.launchPagination(spiderPaginationId, force, groupId);
    }

    @PostMapping("/use-url")
    public String executeByUrl(@RequestBody SpiderReqTO req) throws Exception {
        return spiderService.executeByUrl(req.spiderId(), req.url());
    }

    @PostMapping("/use-prime-key")
    public String executeByPrimeKeyList(@RequestBody SpiderReqTO req) throws Exception {
        return spiderService.executeByPrimeKeyList(req.spiderId(), req.primeKeyList());
    }

    @PostMapping("/preview-extraction")
    public String previewExtraction(@RequestBody SpiderItemTO req) {
        return spiderService.previewExtraction(req);
    }

    @PostMapping(value = { "/preview-extraction-with-file" }, consumes = {
            "multipart/form-data" })
    public String previewExtractionWithFile(
            @RequestPart("file") MultipartFile file,
            @RequestPart("setting") SpiderItemTO setting) throws Exception {
        return spiderService.previewExtractionWithFile(file, setting);
    }
}
