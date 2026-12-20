package com.lsb.listProjectBackend.repository.dynamic.theme;

import com.lsb.listProjectBackend.utils.Global.ThemeItemType;

/** theme_item_map JOIN theme_item 的查詢結果。 */
public interface ThemeItemMapWithItem {
    String getItemId();

    String getHeaderId();

    ThemeItemType getType();

    String getJson();
}
