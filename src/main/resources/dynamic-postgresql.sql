create TABLE IF NOT EXISTS search_bookmark (
    id TEXT NOT NULL,
    name TEXT NOT NULL,
    created_time TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_time TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id)
);

create TABLE IF NOT EXISTS search_bookmark_item (
    id TEXT NOT NULL,
    value TEXT NOT NULL,
    seq INTEGER,
    created_time TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_time TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id, value),
    FOREIGN KEY (id) REFERENCES search_bookmark(id)
);

create TABLE IF NOT EXISTS theme_header (
    header_id TEXT NOT NULL,
    name TEXT NOT NULL,
    version TEXT NOT NULL,
    type TEXT NOT NULL,
    title TEXT NOT NULL,
    update_time NUMERIC NOT NULL,
    theme_image JSONB NOT NULL,
    theme_label_list JSONB NOT NULL,
    theme_dataset_list JSONB NOT NULL,
    theme_custom_list JSONB NOT NULL,
    theme_tag_list JSONB NOT NULL,
    theme_other_setting JSONB NOT NULL,
    seq	INTEGER,
    PRIMARY KEY (header_id)
);

create TABLE IF NOT EXISTS theme_custom_value (
    header_id TEXT NOT NULL,
    by_key TEXT NOT NULL,
    correspond_data_value TEXT NOT NULL,
    custom_value TEXT,
    PRIMARY KEY ( header_id, by_key, correspond_data_value)
);

create TABLE IF NOT EXISTS theme_top_custom_value (
    header_id TEXT NOT NULL,
    by_key TEXT NOT NULL,
    custom_value TEXT,
    PRIMARY KEY ( header_id, by_key)
);

create TABLE IF NOT EXISTS theme_item (
    item_id TEXT NOT NULL,
    type TEXT NOT NULL,
    json TEXT NOT NULL,
    description TEXT,
    updated_time TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY ( item_id, type)
);

create TABLE IF NOT EXISTS theme_item_map (
    item_id TEXT NOT NULL,
    header_id TEXT NOT NULL,
    type TEXT NOT NULL,
    updated_time TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (header_id, type)
);

create TABLE IF NOT EXISTS share_tag (
    share_tag_id TEXT NOT NULL,
    share_tag_name TEXT NOT NULL,
    updated_time TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY ( share_tag_id)
);

create TABLE IF NOT EXISTS share_tag_value (
    share_tag_id TEXT NOT NULL,
    value TEXT NOT NULL,
    updated_time TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY ( share_tag_id, value)
);

create TABLE IF NOT EXISTS share_tag_map (
    share_tag_id TEXT NOT NULL,
    theme_header_id TEXT NOT NULL,
    updated_time TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (share_tag_id, theme_header_id)
);

create TABLE IF NOT EXISTS api_request_config (
    api_id TEXT NOT NULL,
    description TEXT NOT NULL,
    config JSONB NOT NULL,
    created_time TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_time TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (api_id)
);

create TABLE IF NOT EXISTS group_dataset_data (
    group_name TEXT NOT NULL,
    prime_value TEXT NOT NULL,
    json JSONB NOT NULL,
    created_time TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_time TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (group_name, prime_value)
);

create index IF NOT EXISTS  idx_group_name ON group_dataset_data(group_name);
create index IF NOT EXISTS  idx_prime_value ON group_dataset_data(prime_value);

create TABLE IF NOT EXISTS group_dataset (
    group_name TEXT NOT NULL,
    config JSONB NOT NULL,
    created_time TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_time TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (group_name)
);

create TABLE IF NOT EXISTS dataset (
    name TEXT,
    config JSONB NOT NULL,
    created_time TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_time TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (name)
);

create TABLE IF NOT EXISTS dataset_data (
    dataset_name TEXT,
    data JSONB NOT NULL,
    created_time TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_time TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (dataset_name)
);

create TABLE IF NOT EXISTS replace_value_map (
    name TEXT,
    map JSONB NOT NULL,
    created_time TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_time TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (name)
);

create TABLE IF NOT EXISTS theme_hidden (
    header_id TEXT NOT NULL,
    updated_time TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (header_id)
);

create TABLE IF NOT EXISTS cookie_list (
    cookie_id TEXT NOT NULL,
    list JSONB NOT NULL,
    description TEXT,
    updated_time TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (cookie_id)
);

create TABLE IF NOT EXISTS cookie_list_map (
    ref_id TEXT NOT NULL,
    type TEXT NOT NULL,
    cookie_id TEXT NOT NULL,
    updated_time TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (ref_id, type)
);

create TABLE IF NOT EXISTS headers (
    headers_id TEXT NOT NULL,
    list JSONB NOT NULL,
    description TEXT,
    updated_time TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (headers_id)
);

create TABLE IF NOT EXISTS headers_map (
    ref_id TEXT NOT NULL,
    type TEXT NOT NULL,
    headers_id TEXT NOT NULL,
    updated_time TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (ref_id, type)
);

create TABLE IF NOT EXISTS spider_config (
    spider_id TEXT NOT NULL,
    description TEXT NOT NULL,
    prime_key_size INTEGER NOT NULL,
    request_interval_ms BIGINT NOT NULL DEFAULT 0,
    test_data JSONB NOT NULL,
    is_url_based INTEGER NOT NULL DEFAULT 0,
    updated_time TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (spider_id)
);

create TABLE IF NOT EXISTS spider_mapping (
    spider_id TEXT NOT NULL,
    execution_order INTEGER NOT NULL,
    spider_item_id TEXT NOT NULL,
    updated_time TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (spider_id, execution_order)
);

create index IF NOT EXISTS idx_spider_mapping_spider_item_id ON spider_mapping(spider_item_id);

create TABLE IF NOT EXISTS spider_item (
    spider_item_id TEXT NOT NULL,
    description TEXT NOT NULL,
    item_setting JSONB NOT NULL,
    updated_time TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (spider_item_id)
);

create TABLE IF NOT EXISTS spider_pagination (
    spider_pagination_id TEXT,
    pagination_config JSONB NOT NULL,
    created_time TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_time TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (spider_pagination_id)
);

create TABLE IF NOT EXISTS spider_pagination_data (
    spider_pagination_id TEXT,
    group_id TEXT NOT NULL,
    data_id TEXT NOT NULL,
    data JSONB NOT NULL,
    created_time TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_time TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    last_success_time TIMESTAMP,
    PRIMARY KEY (spider_pagination_id, group_id, data_id)
);

create TABLE IF NOT EXISTS host_credential (
    host TEXT NOT NULL,
    headers JSONB NOT NULL DEFAULT '[]',
    cookies JSONB NOT NULL DEFAULT '[]',
    updated_time TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (host)
);

create TABLE IF NOT EXISTS notification (
    notification_id TEXT NOT NULL,
    type TEXT NOT NULL,
    severity TEXT NOT NULL DEFAULT 'INFO',
    message TEXT NOT NULL,
    params JSONB NOT NULL DEFAULT '{}',
    dedup_key TEXT UNIQUE,
    occurrence_count INTEGER NOT NULL DEFAULT 1,
    read_time TIMESTAMP,
    created_time TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_time TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (notification_id)
);

create index IF NOT EXISTS idx_notification_updated_time ON notification(updated_time);
