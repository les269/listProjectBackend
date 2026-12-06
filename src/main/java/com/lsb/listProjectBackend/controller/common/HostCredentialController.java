package com.lsb.listProjectBackend.controller.common;

import com.lsb.listProjectBackend.domain.common.HostCredentialTO;
import com.lsb.listProjectBackend.domain.common.HostCredentialTestReqTO;
import com.lsb.listProjectBackend.domain.common.HostCredentialTestResultTO;
import com.lsb.listProjectBackend.service.common.HostCredentialService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@CrossOrigin("*")
@RestController
@RequestMapping("/api/host-credential")
@RequiredArgsConstructor
public class HostCredentialController {
    private final HostCredentialService hostCredentialService;

    @GetMapping("/all")
    public List<HostCredentialTO> getAll() {
        return hostCredentialService.getAll();
    }

    @GetMapping
    public HostCredentialTO getByHost(@RequestParam("host") String host) {
        return hostCredentialService.getByHost(host);
    }

    @PostMapping("/update")
    public void update(@RequestBody HostCredentialTO req) {
        hostCredentialService.update(req);
    }

    @DeleteMapping("/delete")
    public void delete(@RequestParam("host") String host) {
        hostCredentialService.delete(host);
    }

    /** 用輸入的 headers 與 cookies 試打網址，不會儲存。 */
    @PostMapping("/test")
    public HostCredentialTestResultTO test(@RequestBody HostCredentialTestReqTO req) {
        return hostCredentialService.test(req);
    }
}
