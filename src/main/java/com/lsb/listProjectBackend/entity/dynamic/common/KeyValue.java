package com.lsb.listProjectBackend.entity.dynamic.common;

/** 一組名稱與值，存成 JSON 陣列中的一個元素，例如 host_credential 的 headers 與 cookies。 */
public record KeyValue(String key, String value) {
}
