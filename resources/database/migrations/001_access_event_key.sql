-- 仅用于已有库。旧明细保留 NULL，新事件使用生产端提供的唯一标识。
ALTER TABLE t_link_access_logs
    ADD COLUMN event_key VARCHAR(64) CHARACTER SET ascii COLLATE ascii_bin DEFAULT NULL COMMENT '访问事件唯一标识',
    ADD UNIQUE KEY uk_event_key (event_key);
