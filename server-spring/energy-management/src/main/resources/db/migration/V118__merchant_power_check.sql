-- =====================================================================
-- V118 商户用电设备管理 P1
-- 1) 商管整改任务增加来源定位列（复用 qr_inspection_issue 闭环）
-- 2) 新增「提交用电安全检查」权限码
-- 3) 预置设备课月检计划（复用 qr_inspection_plan + 既有到期推送任务）
-- =====================================================================

-- ---------- 1. qr_inspection_issue 来源列（幂等） ----------
SET @ddl = CONCAT_WS(', ',
  IF((SELECT COUNT(*) FROM information_schema.COLUMNS WHERE TABLE_SCHEMA=DATABASE() AND TABLE_NAME='qr_inspection_issue' AND COLUMN_NAME='source_type')=0,
     'ADD COLUMN source_type VARCHAR(32) NULL', NULL),
  IF((SELECT COUNT(*) FROM information_schema.COLUMNS WHERE TABLE_SCHEMA=DATABASE() AND TABLE_NAME='qr_inspection_issue' AND COLUMN_NAME='source_id')=0,
     'ADD COLUMN source_id BIGINT NULL', NULL),
  IF((SELECT COUNT(*) FROM information_schema.COLUMNS WHERE TABLE_SCHEMA=DATABASE() AND TABLE_NAME='qr_inspection_issue' AND COLUMN_NAME='merchant_id')=0,
     'ADD COLUMN merchant_id BIGINT NULL', NULL)
);
SET @sql = IF(@ddl IS NULL OR @ddl = '', 'SELECT 1', CONCAT('ALTER TABLE qr_inspection_issue ', @ddl));
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @ddl = CONCAT_WS(', ',
  IF((SELECT COUNT(*) FROM information_schema.STATISTICS WHERE TABLE_SCHEMA=DATABASE() AND TABLE_NAME='qr_inspection_issue' AND INDEX_NAME='idx_qri_source')=0,
     'ADD KEY idx_qri_source (source_type, source_id)', NULL),
  IF((SELECT COUNT(*) FROM information_schema.STATISTICS WHERE TABLE_SCHEMA=DATABASE() AND TABLE_NAME='qr_inspection_issue' AND INDEX_NAME='idx_qri_merchant')=0,
     'ADD KEY idx_qri_merchant (merchant_id, stall_id)', NULL)
);
SET @sql = IF(@ddl IS NULL OR @ddl = '', 'SELECT 1', CONCAT('ALTER TABLE qr_inspection_issue ', @ddl));
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

-- ---------- 2. 权限码 ----------
INSERT INTO sys_permission (code, name, module_code, module_name, action_type, sort_order, description) VALUES
('merchant.power.check', '提交商户用电安全检查', 'merchant-power', '商户用电管理', 'EDIT', 614, '扫码进入铺位工作台，逐台提交商户用电设备检查')
ON DUPLICATE KEY UPDATE name = VALUES(name), module_code = VALUES(module_code), module_name = VALUES(module_name),
  action_type = VALUES(action_type), sort_order = VALUES(sort_order), description = VALUES(description);

INSERT IGNORE INTO sys_role_permission (role_id, permission_id)
SELECT r.id, p.id FROM sys_role r CROSS JOIN sys_permission p
WHERE r.code IN ('SUPER_ADMIN','SYSTEM_ADMIN','PROPERTY_MANAGER','WY_SB_KZ','WY_SB_BZ')
  AND p.code = 'merchant.power.check';

-- ---------- 3. 设备课月检计划 ----------
-- 首次提醒时间取「下一个 1 日 09:00」，避免迁移部署当下立即推送
INSERT INTO qr_inspection_plan (scene, dept_code, dept_id, template_id, day_of_month, push_time, enabled, next_due_at)
SELECT 'MERCHANT_POWER', d.code, d.id, NULL, 1, '09:00', 1,
       CASE
         WHEN NOW() < CAST(CONCAT(DATE_FORMAT(CURDATE(), '%Y-%m-01'), ' 09:00:00') AS DATETIME)
           THEN CAST(CONCAT(DATE_FORMAT(CURDATE(), '%Y-%m-01'), ' 09:00:00') AS DATETIME)
         ELSE CAST(CONCAT(DATE_FORMAT(DATE_ADD(CURDATE(), INTERVAL 1 MONTH), '%Y-%m-01'), ' 09:00:00') AS DATETIME)
       END
FROM sys_department d
WHERE d.code = 'PROP_EQ' AND d.enabled = 1
  AND NOT EXISTS (
    SELECT 1 FROM qr_inspection_plan p
    WHERE p.scene = 'MERCHANT_POWER' AND p.dept_code = d.code AND p.enabled = 1
  );
