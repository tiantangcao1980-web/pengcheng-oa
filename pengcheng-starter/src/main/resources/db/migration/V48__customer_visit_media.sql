-- =============================================================================
-- V48: customer_visit 扩展媒体字段（图文 / 语音上报）
-- =============================================================================
-- 背景：移动端驻场上报到访信息时，需要携带照片/语音/小视频等多媒体证据。
-- 软更新：仅 ADD COLUMN，不破坏现有数据，老应用读取时这些字段为 NULL。
-- =============================================================================

ALTER TABLE `customer_visit`
    ADD COLUMN `media_type` VARCHAR(16) NULL DEFAULT NULL COMMENT '媒体类型: image/voice/video/mixed' AFTER `remark`,
    ADD COLUMN `media_urls` JSON NULL DEFAULT NULL COMMENT '媒体 URL 列表（JSON 数组）' AFTER `media_type`,
    ADD COLUMN `voice_duration` INT NULL DEFAULT NULL COMMENT '语音时长（秒），仅 media_type=voice 有效' AFTER `media_urls`;
