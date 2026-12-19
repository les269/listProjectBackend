package com.lsb.listProjectBackend.service.connection;

import com.lsb.listProjectBackend.domain.connection.ApiRequestConfigTO;
import com.lsb.listProjectBackend.domain.connection.SingalCallApiReqTO;

import java.util.List;
import tools.jackson.databind.JsonNode;

public interface ApiRequestConfigService {
    boolean isExist(String apiId);
    List<ApiRequestConfigTO> getAll();
    List<ApiRequestConfigTO> getListById(List<String> apiIds);
    ApiRequestConfigTO getById(String apiId);
    void update(ApiRequestConfigTO apiRequestConfigTO);
    void delete(ApiRequestConfigTO apiRequestConfigTO);
    /**
     * 以已讀出的設定呼叫 API：先用 params 替換設定中的 JSONPath 樣板再送出，不存取資料庫，可在迴圈中使用。
     * 會直接修改 apiRequestConfig 的設定內容，同一份設定不要重複使用。
     */
    JsonNode callApiWithParams(ApiRequestConfigTO apiRequestConfig, JsonNode params) throws Exception;
    JsonNode singalCallApi(SingalCallApiReqTO request) throws Exception;
}
