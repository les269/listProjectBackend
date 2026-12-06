package com.lsb.listProjectBackend.service.common;

import com.lsb.listProjectBackend.domain.common.HostCredentialTO;
import com.lsb.listProjectBackend.domain.common.HostCredentialTestReqTO;
import com.lsb.listProjectBackend.domain.common.HostCredentialTestResultTO;

import java.util.List;
import java.util.Map;

public interface HostCredentialService {

    List<HostCredentialTO> getAll();

    HostCredentialTO getByHost(String host);

    /** 全部憑證，key 為 host；執行爬蟲前一次讀出，供迴圈中查詢。 */
    Map<String, HostCredentialTO> getAllMap();

    void update(HostCredentialTO req);

    void delete(String host);

    HostCredentialTestResultTO test(HostCredentialTestReqTO req);
}
