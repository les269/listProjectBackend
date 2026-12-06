package com.lsb.listProjectBackend.domain.common;

import com.lsb.listProjectBackend.entity.dynamic.common.KeyValue;

import java.util.List;

/** 用指定的 headers 與 cookies 試打網址，確認憑證是否有效。 */
public record HostCredentialTestReqTO(String url, List<KeyValue> headers, List<KeyValue> cookies) {
}
