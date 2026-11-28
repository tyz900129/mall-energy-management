-- =====================================================================
-- V117 商户用电设备管理 P0
-- 1) 设备台账 / 用电检查 / 逐设备结果 / 维护记录 四张表
-- 2) patrol_issue 增加来源与商户铺位定位列（P1 异常转整改使用）
-- 3) 权限码、菜单、角色授权
-- 4) 巡检类型与用电安全检查表单模板（P1 周期计划使用）
-- 默认检查周期：月检（30 天）
-- =====================================================================

CREATE TABLE IF NOT EXISTS merchant_power_device (
  id               BIGINT PRIMARY KEY AUTO_INCREMENT,
  merchant_id      BIGINT        NOT NULL,
  stall_id         BIGINT        NOT NULL,
  device_name      VARCHAR(128)  NOT NULL,
  device_type      VARCHAR(32)   NOT NULL DEFAULT 'OTHER',
  brand            VARCHAR(64),
  model            VARCHAR(64),
  rated_power_kw   DECIMAL(10,3),
  quantity         INT           NOT NULL DEFAULT 1,
  check_cycle      VARCHAR(16)   NOT NULL DEFAULT 'MONTHLY',
  cycle_days       INT           NOT NULL DEFAULT 30,
  last_check_at    DATETIME(3),
  next_check_at    DATETIME(3),
  status           VARCHAR(16)   NOT NULL DEFAULT 'ACTIVE',
  archived_at      DATETIME(3),
  archive_reason   VARCHAR(255),
  remark           VARCHAR(500),
  created_by       VARCHAR(64),
  updated_by       VARCHAR(64),
  created_at       DATETIME(3)   NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  updated_at       DATETIME(3)   NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
  KEY idx_mpd_merchant (merchant_id, status),
  KEY idx_mpd_stall (stall_id, status),
  KEY idx_mpd_next_check (next_check_at, status)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS merchant_power_check (
  id                BIGINT PRIMARY KEY AUTO_INCREMENT,
  check_no          VARCHAR(40)   NOT NULL,
  merchant_id       BIGINT        NOT NULL,
  stall_id          BIGINT        NOT NULL,
  plan_id           BIGINT,
  task_id           BIGINT,
  period_key        VARCHAR(32),
  check_type        VARCHAR(16)   NOT NULL DEFAULT 'MONTHLY',
  checker_id        BIGINT,
  checker_name      VARCHAR(64),
  checked_at        DATETIME(3)   NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  result            VARCHAR(16)   NOT NULL DEFAULT 'PASS',
  issue_count       INT           NOT NULL DEFAULT 0,
  photo_urls_json   TEXT,
  remark            VARCHAR(500),
  created_at        DATETIME(3)   NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  UNIQUE KEY uk_mpc_check_no (check_no),
  KEY idx_mpc_merchant (merchant_id, checked_at),
  KEY idx_mpc_stall_period (stall_id, period_key)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS merchant_power_check_item (
  id                BIGINT PRIMARY KEY AUTO_INCREMENT,
  check_id          BIGINT        NOT NULL,
  device_id         BIGINT        NOT NULL,
  device_name       VARCHAR(128)  NOT NULL,
  result            VARCHAR(16)   NOT NULL DEFAULT 'IN_USE',
  note              VARCHAR(500),
  photo_urls_json   TEXT,
  created_at        DATETIME(3)   NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  KEY idx_mpci_check (check_id),
  KEY idx_mpci_device (device_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS merchant_power_maintenance_log (
  id                BIGINT PRIMARY KEY AUTO_INCREMENT,
  device_id         BIGINT        NOT NULL,
  merchant_id       BIGINT        NOT NULL,
  stall_id          BIGINT        NOT NULL,
  log_type          VARCHAR(16)   NOT NULL DEFAULT 'ROUTINE',
  maintained_at     DATETIME(3)   NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  maintainer        VARCHAR(64),
  content           VARCHAR(1000),
  photo_urls_json   TEXT,
  created_at        DATETIME(3)   NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  KEY idx_mpml_device (device_id, maintained_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- patrol_issue 加列（幂等：按 information_schema 判断后再 ALTER）
SET @ddl = CONCAT_WS(', ',
  IF((SELECT COUNT(*) FROM information_schema.COLUMNS WHERE TABLE_SCHEMA=DATABASE() AND TABLE_NAME='patrol_issue' AND COLUMN_NAME='source_type')=0,
     'ADD COLUMN source_type VARCHAR(32) NULL', NULL),
  IF((SELECT COUNT(*) FROM information_schema.COLUMNS WHERE TABLE_SCHEMA=DATABASE() AND TABLE_NAME='patrol_issue' AND COLUMN_NAME='source_id')=0,
     'ADD COLUMN source_id BIGINT NULL', NULL),
  IF((SELECT COUNT(*) FROM information_schema.COLUMNS WHERE TABLE_SCHEMA=DATABASE() AND TABLE_NAME='patrol_issue' AND COLUMN_NAME='stall_id')=0,
     'ADD COLUMN stall_id BIGINT NULL', NULL),
  IF((SELECT COUNT(*) FROM information_schema.COLUMNS WHERE TABLE_SCHEMA=DATABASE() AND TABLE_NAME='patrol_issue' AND COLUMN_NAME='merchant_id')=0,
     'ADD COLUMN merchant_id BIGINT NULL', NULL)
);
SET @sql = IF(@ddl IS NULL OR @ddl = '', 'SELECT 1', CONCAT('ALTER TABLE patrol_issue ', @ddl));
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @ddl = CONCAT_WS(', ',
  IF((SELECT COUNT(*) FROM information_schema.STATISTICS WHERE TABLE_SCHEMA=DATABASE() AND TABLE_NAME='patrol_issue' AND INDEX_NAME='idx_patrol_issue_source')=0,
     'ADD KEY idx_patrol_issue_source (source_type, source_id)', NULL),
  IF((SELECT COUNT(*) FROM information_schema.STATISTICS WHERE TABLE_SCHEMA=DATABASE() AND TABLE_NAME='patrol_issue' AND INDEX_NAME='idx_patrol_issue_merchant')=0,
     'ADD KEY idx_patrol_issue_merchant (merchant_id, stall_id)', NULL)
);
SET @sql = IF(@ddl IS NULL OR @ddl = '', 'SELECT 1', CONCAT('ALTER TABLE patrol_issue ', @ddl));
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

-- 权限码
INSERT INTO sys_permission (code, name, module_code, module_name, action_type, sort_order, description) VALUES
('merchant.power.view',            '查看商户用电设备台账', 'merchant-power', '商户用电管理', 'VIEW', 610, '查看商户铺位用电设备台账与检查信息'),
('merchant.power.manage',          '维护商户用电设备台账', 'merchant-power', '商户用电管理', 'EDIT', 611, '新增、编辑、归档商户用电设备'),
('merchant.power.import',          '导入导出商户用电设备', 'merchant-power', '商户用电管理', 'EDIT', 612, '下载模板、批量导入与导出设备台账'),
('merchant.power.contact.manage',  '维护商户负责人信息',   'merchant-power', '商户用电管理', 'EDIT', 613, '责任商管维护商户负责人姓名与电话')
ON DUPLICATE KEY UPDATE name = VALUES(name), module_code = VALUES(module_code), module_name = VALUES(module_name),
  action_type = VALUES(action_type), sort_order = VALUES(sort_order), description = VALUES(description);

-- 管理员、物业管理员、物业设备课：台账全量
INSERT IGNORE INTO sys_role_permission (role_id, permission_id)
SELECT r.id, p.id FROM sys_role r CROSS JOIN sys_permission p
WHERE r.code IN ('SUPER_ADMIN','SYSTEM_ADMIN','PROPERTY_MANAGER','WY_SB_KZ')
  AND p.code IN ('merchant.power.view','merchant.power.manage','merchant.power.import','merchant.power.contact.manage');

-- 责任商管：可维护商户负责人信息
INSERT IGNORE INTO sys_role_permission (role_id, permission_id)
SELECT r.id, p.id FROM sys_role r CROSS JOIN sys_permission p
WHERE r.code = 'APPLICANT' AND p.code = 'merchant.power.contact.manage';

-- 菜单
INSERT IGNORE INTO sys_menu (parent_id, code, name, path, icon, type, sort_order, enabled)
VALUES (0, 'merchant-power', '商户用电管理', '/merchant-power', 'office', 'MENU', 47, 1);

INSERT IGNORE INTO sys_menu (parent_id, code, name, path, icon, type, sort_order, enabled)
SELECT t.id, m.code, m.name, m.path, m.icon, m.type, m.sort_order, m.enabled
FROM (
  SELECT 'merchant-power:devices' AS code, '设备台账' AS name, '/merchant-power/devices' AS path,
         'list' AS icon, 'MENU' AS type, 1 AS sort_order, 1 AS enabled
) m
CROSS JOIN (SELECT id FROM sys_menu WHERE code = 'merchant-power' LIMIT 1) t;

INSERT IGNORE INTO sys_role_menu (role_id, menu_id)
SELECT r.id, m.id FROM sys_role r CROSS JOIN sys_menu m
WHERE r.code IN ('SUPER_ADMIN','SYSTEM_ADMIN','PROPERTY_MANAGER','WY_SB_KZ')
  AND (m.code = 'merchant-power' OR m.code = 'merchant-power:devices');

-- 巡检类型与表单模板（P1 周期计划引用）
INSERT INTO inspection_type (code, name, target_category, description, enabled)
VALUES ('MERCHANT_POWER', '商户用电安全检查', 'STALL', '商户铺位用电设备安全检查，默认月检', 1)
ON DUPLICATE KEY UPDATE name = VALUES(name), target_category = VALUES(target_category),
  description = VALUES(description), enabled = 1;

INSERT INTO inspection_template (inspection_type_id, name, version_no, fields_json, enabled)
SELECT t.id, '商户用电安全检查表', 1,
'[{"key":"panel","label":"配电箱、开关外观完好，无烧蚀破损","controlType":"RADIO","required":true,"options":["正常","异常"]},
  {"key":"wiring","label":"线路无破损、无老化、无私拉乱接","controlType":"RADIO","required":true,"options":["正常","异常"]},
  {"key":"socket","label":"插座、插头无过载发热痕迹","controlType":"RADIO","required":true,"options":["正常","异常"]},
  {"key":"loop","label":"大功率设备使用独立回路","controlType":"RADIO","required":true,"options":["正常","异常"]},
  {"key":"grounding","label":"设备接地可靠","controlType":"RADIO","required":true,"options":["正常","异常"]},
  {"key":"surrounding","label":"设备周边无易燃物堆放","controlType":"RADIO","required":true,"options":["正常","异常"]},
  {"key":"other","label":"其他用电安全隐患","controlType":"RADIO","required":false,"options":["正常","异常"]}]', 1
FROM inspection_type t
WHERE t.code = 'MERCHANT_POWER'
  AND NOT EXISTS (
    SELECT 1 FROM inspection_template x
    WHERE x.inspection_type_id = t.id AND x.name = '商户用电安全检查表'
  );
