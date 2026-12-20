package com.lsb.listProjectBackend.domain.theme;

import tools.jackson.databind.JsonNode;
import com.lsb.listProjectBackend.utils.Global;

public record ThemeItemMapWithItemTO(String itemId, String headerId, Global.ThemeItemType type, JsonNode json) {
}
