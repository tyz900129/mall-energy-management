-- =====================================================================
-- V119 报修模块 P0
-- 1) merchant / stall 表补商户类型字段（与 V33 能源分析维度对齐）
-- 2) 报修工单主表 + 流转日志 + 关键词关联
-- 3) 视频规则 + 关键词词典
-- 4) 自定义位置字典（覆盖铺位/部门之外的位置，如室外、屋顶）
-- 5) 权限码 + 授给设备课班组（WY_SB_KZ / WY_SB_BZ）
-- 6) 预置危险关键词 + 教学视频规则
-- =====================================================================

-- ---------- 1. merchant / stall 补商户类型 ----------
SET @ddl = CONCAT_WS(', ',
  IF((SELECT COUNT(*) FROM information_schema.COLUMNS WHERE TABLE_SCHEMA=DATABASE() AND TABLE_NAME='merchant' AND COLUMN_NAME='merchant_type')=0,
     'ADD COLUMN merchant_type VARCHAR(32) NULL AFTER merchant_name', NULL),
  IF((SELECT COUNT(*) FROM information_schema.COLUMNS WHERE TABLE_SCHEMA=DATABASE() AND TABLE_NAME='merchant' AND COLUMN_NAME='merchant_type')=0,
     'ADD COLUMN merchant_type_source VARCHAR(16) NULL AFTER merchant_type', NULL)
);
SET @sql = IF(@ddl IS NULL OR @ddl = '', 'SELECT 1', CONCAT('ALTER TABLE merchant ', @ddl));
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @ddl = IF((SELECT COUNT(*) FROM information_schema.COLUMNS WHERE TABLE_SCHEMA=DATABASE() AND TABLE_NAME='stall' AND COLUMN_NAME='merchant_type')=0,
  'ADD COLUMN merchant_type VARCHAR(32) NULL AFTER current_merchant_id', NULL);
SET @sql = IF(@ddl IS NULL, 'SELECT 1', CONCAT('ALTER TABLE stall ', @ddl));
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

-- ---------- 2. 报修工单主表 ----------
CREATE TABLE IF NOT EXISTS repair_ticket (
  id BIGINT PRIMARY KEY AUTO_INCREMENT,
  ticket_no VARCHAR(40) NOT NULL UNIQUE COMMENT '编号 RP-{CAT}-yyyyMMdd-序号',
  category VARCHAR(8) NOT NULL DEFAULT 'OTH' COMMENT 'ELE电气/WAT水暖/AIR空调/OTH其他',
  -- 位置
  stall_id BIGINT NULL COMMENT '关联铺位（商户扫码时带出）',
  merchant_id BIGINT NULL,
  merchant_type VARCHAR(32) NULL COMMENT '冗余自 merchant.merchant_type',
  dept_id BIGINT NULL COMMENT '报修人所属部门（员工扫码时带出）',
  floor_name VARCHAR(64) NULL,
  location_text VARCHAR(255) NULL COMMENT '自由位置描述',
  custom_location_id BIGINT NULL COMMENT '自定义位置（非铺位）',
  -- 提交人
  submit_source VARCHAR(16) NOT NULL DEFAULT 'PUBLIC' COMMENT 'MERCHANT_QR/STAFF_QR/PUBLIC',
  submitter_user_id BIGINT NULL,
  submitter_name VARCHAR(64) NULL,
  submitter_phone VARCHAR(32) NULL,
  -- 问题
  title VARCHAR(255) NOT NULL,
  description TEXT NOT NULL,
  photo_urls_json JSON NULL,
  danger_flag TINYINT NOT NULL DEFAULT 0,
  matched_video_rule_ids JSON NULL,
  -- 状态机：pending / assigned / accepted / processing / closed
  status VARCHAR(16) NOT NULL DEFAULT 'pending',
  assignee_user_id BIGINT NULL,
  assigned_by BIGINT NULL COMMENT '干部派单人',
  assigned_at DATETIME(3) NULL,
  accepted_at DATETIME(3) NULL,
  started_at DATETIME(3) NULL,
  arrived_at DATETIME(3) NULL COMMENT '到场签到时间',
  closed_at DATETIME(3) NULL,
  -- 完结
  resolution TEXT NULL,
  close_photo_urls_json JSON NULL,
  satisfaction TINYINT NULL COMMENT '1-5 星',
  -- 升级
  escalation_level TINYINT NOT NULL DEFAULT 0 COMMENT '0普通/1提醒主管/2加急值班经理',
  last_escalated_at DATETIME(3) NULL,
  -- 重复报修检测
  duplicate_of_ticket_id BIGINT NULL,
  -- 自助解决埋点
  self_help_resolved TINYINT NOT NULL DEFAULT 0,
  -- 审计
  created_by VARCHAR(64),
  updated_by VARCHAR(64),
  created_at DATETIME(3) DEFAULT CURRENT_TIMESTAMP(3),
  updated_at DATETIME(3) DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
  INDEX idx_status (status),
  INDEX idx_assignee (assignee_user_id, status),
  INDEX idx_created (created_at),
  INDEX idx_danger (danger_flag, status),
  INDEX idx_stall_time (stall_id, created_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- ---------- 3. 流转日志 ----------
CREATE TABLE IF NOT EXISTS repair_ticket_log (
  id BIGINT PRIMARY KEY AUTO_INCREMENT,
  ticket_id BIGINT NOT NULL,
  action VARCHAR(32) NOT NULL COMMENT 'submit/assign/claim/accept/start/arrive/close/reject/hangup/reassign/escalate',
  from_status VARCHAR(16),
  to_status VARCHAR(16),
  operator_id BIGINT NULL,
  operator_name VARCHAR(64),
  note TEXT NULL,
  photo_urls_json JSON NULL,
  created_at DATETIME(3) DEFAULT CURRENT_TIMESTAMP(3),
  INDEX idx_ticket (ticket_id),
  INDEX idx_created (created_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- ---------- 4. 关键词词典 ----------
CREATE TABLE IF NOT EXISTS repair_keyword_dict (
  id BIGINT PRIMARY KEY AUTO_INCREMENT,
  keyword VARCHAR(64) NOT NULL UNIQUE,
  category VARCHAR(32) NULL COMMENT 'ELE/WAT/AIR/OTH',
  danger_flag TINYINT NOT NULL DEFAULT 0,
  status VARCHAR(16) NOT NULL DEFAULT 'ACTIVE' COMMENT 'ACTIVE/PENDING/REJECTED',
  hit_count INT NOT NULL DEFAULT 0,
  created_at DATETIME(3) DEFAULT CURRENT_TIMESTAMP(3),
  updated_at DATETIME(3) DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- ---------- 5. 工单-关键词关联（供词云） ----------
CREATE TABLE IF NOT EXISTS repair_ticket_keyword (
  id BIGINT PRIMARY KEY AUTO_INCREMENT,
  ticket_id BIGINT NOT NULL,
  keyword VARCHAR(64) NOT NULL,
  category VARCHAR(32) NULL,
  created_at DATETIME(3) DEFAULT CURRENT_TIMESTAMP(3),
  UNIQUE KEY uk_ticket_keyword (ticket_id, keyword),
  INDEX idx_keyword_time (keyword, created_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- ---------- 6. 教学视频规则 ----------
CREATE TABLE IF NOT EXISTS repair_video_rule (
  id BIGINT PRIMARY KEY AUTO_INCREMENT,
  keyword VARCHAR(128) NOT NULL,
  category VARCHAR(32) NULL,
  title VARCHAR(255) NOT NULL,
  description VARCHAR(255) NULL,
  video_url VARCHAR(512) NOT NULL,
  thumbnail_url VARCHAR(512) NULL,
  duration_sec INT NULL,
  danger_level VARCHAR(16) NOT NULL DEFAULT 'NORMAL' COMMENT 'NORMAL/DANGER',
  self_help_count INT NOT NULL DEFAULT 0,
  ticket_created_count INT NOT NULL DEFAULT 0,
  sort INT NOT NULL DEFAULT 0,
  enabled TINYINT NOT NULL DEFAULT 1,
  created_at DATETIME(3) DEFAULT CURRENT_TIMESTAMP(3),
  updated_at DATETIME(3) DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
  INDEX idx_keyword (keyword, enabled)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- ---------- 7. 自定义位置字典（非铺位场景） ----------
CREATE TABLE IF NOT EXISTS repair_custom_location (
  id BIGINT PRIMARY KEY AUTO_INCREMENT,
  floor_name VARCHAR(64) NULL,
  name VARCHAR(128) NOT NULL COMMENT '如:室外停车场、屋顶、卸货平台',
  sort INT NOT NULL DEFAULT 0,
  enabled TINYINT NOT NULL DEFAULT 1,
  created_at DATETIME(3) DEFAULT CURRENT_TIMESTAMP(3)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- ---------- 8. 权限码 ----------
INSERT INTO sys_permission (code, name, module_code, module_name, action_type, sort_order, description) VALUES
('repair.view',          '查看报修工单',     'repair', '报修管理', 'VIEW', 700, '查看工作台/工单列表'),
('repair.create',        '提交报修',         'repair', '报修管理', 'EDIT', 701, '扫码或登录后提交报修单'),
('repair.claim',         '抢单',             'repair', '报修管理', 'EDIT', 702, '设备班员工在待抢单池接单'),
('repair.assign',        '派单',             'repair', '报修管理', 'EDIT', 703, '干部将工单指定给某员工'),
('repair.accept',        '接单确认',         'repair', '报修管理', 'EDIT', 704, '被指派人确认接单'),
('repair.close',         '完结工单',         'repair', '报修管理', 'EDIT', 705, '仅当前 assignee 可完结自己的工单'),
('repair.reassign',      '转单',             'repair', '报修管理', 'EDIT', 706, '干部将 A 的单转给 B'),
('repair.reject',        '驳回/挂起',        'repair', '报修管理', 'EDIT', 707, '驳回回到待抢单'),
('repair.stats.view',    '维修数据仪表盘',   'repair', '报修管理', 'VIEW', 708, '日/周/月统计、部门、楼层、词云'),
('repair.config.view',   '报修配置查看',     'repair', '报修管理', 'VIEW', 709, '位置/词典/视频规则查看'),
('repair.config.manage', '报修配置管理',     'repair', '报修管理', 'EDIT', 710, '位置/词典/视频规则编辑')
ON DUPLICATE KEY UPDATE name = VALUES(name), module_code = VALUES(module_code), module_name = VALUES(module_name),
  action_type = VALUES(action_type), sort_order = VALUES(sort_order), description = VALUES(description);

-- 授权：设备课主管/班组为处理主力
INSERT IGNORE INTO sys_role_permission (role_id, permission_id)
SELECT r.id, p.id FROM sys_role r CROSS JOIN sys_permission p
WHERE r.code IN ('SUPER_ADMIN','SYSTEM_ADMIN','PROPERTY_MANAGER','WY_SB_KZ','WY_SB_BZ')
  AND p.code IN ('repair.view','repair.create','repair.claim','repair.accept','repair.close','repair.stats.view');

-- 派单/转单/驳回/配置：仅主管+管理员
INSERT IGNORE INTO sys_role_permission (role_id, permission_id)
SELECT r.id, p.id FROM sys_role r CROSS JOIN sys_permission p
WHERE r.code IN ('SUPER_ADMIN','SYSTEM_ADMIN','PROPERTY_MANAGER','WY_SB_KZ')
  AND p.code IN ('repair.assign','repair.reassign','repair.reject','repair.config.view','repair.config.manage');

-- ---------- 9. 预置关键词词典 ----------
INSERT IGNORE INTO repair_keyword_dict (keyword, category, danger_flag) VALUES
('漏电', 'ELE', 1),('触电', 'ELE', 1),('跳闸', 'ELE', 0),('短路', 'ELE', 1),
('停电', 'ELE', 0),('断电', 'ELE', 0),('灯不亮', 'ELE', 0),('灯闪', 'ELE', 0),
('插座', 'ELE', 0),('开关', 'ELE', 0),('嗡嗡声', 'ELE', 0),('火花', 'ELE', 1),
('漏水', 'WAT', 0),('渗水', 'WAT', 0),('滴水', 'WAT', 0),('下水', 'WAT', 0),
('堵塞', 'WAT', 0),('爆管', 'WAT', 1),('水压', 'WAT', 0),('水龙头', 'WAT', 0),
('空调', 'AIR', 0),('不制冷', 'AIR', 0),('不制热', 'AIR', 0),('异响', 'AIR', 0),
('异味', 'OTH', 0),('燃气泄漏', 'OTH', 1),('煤气', 'OTH', 1),('起火', 'OTH', 1),
('冒烟', 'OTH', 1),('松动', 'OTH', 0);

-- ---------- 10. 预置教学视频规则（占位 URL，管理员后续替换） ----------
INSERT IGNORE INTO repair_video_rule (keyword, category, title, description, video_url, danger_level, sort) VALUES
('漏电', 'ELE', '漏电保护器跳闸自查', '先断电再操作，检查线路是否老化', '/videos/ele-leakage.mp4', 'DANGER', 1),
('跳闸', 'ELE', '空开跳闸处理流程', '常见原因：过载/短路/漏保', '/videos/ele-trip.mp4', 'NORMAL', 2),
('灯不亮', 'ELE', '灯具不亮自查指南', '排查灯泡/开关/线路', '/videos/ele-light.mp4', 'NORMAL', 3),
('漏水', 'WAT', '水管漏水应急处理', '关闭近端阀门，联系维修', '/videos/wat-leak.mp4', 'NORMAL', 4),
('空调不制冷', 'AIR', '空调不制冷自查（滤网清洁）', '清洁滤网/检查电源模式', '/videos/air-filter.mp4', 'NORMAL', 5),
('燃气泄漏', 'OTH', '燃气泄漏应急处置', '严禁开关电器，开窗通风，撤离', '/videos/gas-leak.mp4', 'DANGER', 6);
