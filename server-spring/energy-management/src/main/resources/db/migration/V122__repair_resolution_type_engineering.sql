-- 报修处置结果 + 工程跟进
SET @col := (SELECT COUNT(*) FROM information_schema.COLUMNS
  WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'repair_ticket' AND COLUMN_NAME = 'resolution_type');
SET @sql := IF(@col = 0,
  'ALTER TABLE repair_ticket ADD COLUMN resolution_type VARCHAR(32) NULL COMMENT ''DONE/OUT_OF_SCOPE/TRANSFER_ENGINEERING'' AFTER resolution',
  'SELECT 1');
PREPARE stmt FROM @sql;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

INSERT INTO sys_permission (code, name, module_code, module_name, action_type, sort_order, description) VALUES
('repair.engineering.view',   '查看工程跟进', 'repair', '报修管理', 'VIEW', 711, '工程专员查看移交工程跟进的工单'),
('repair.engineering.handle', '处理工程跟进', 'repair', '报修管理', 'EDIT', 712, '工程专员提交工程处置结果')
ON DUPLICATE KEY UPDATE name = VALUES(name), module_code = VALUES(module_code), module_name = VALUES(module_name),
  action_type = VALUES(action_type), sort_order = VALUES(sort_order), description = VALUES(description);

INSERT IGNORE INTO sys_role_permission (role_id, permission_id)
SELECT r.id, p.id FROM sys_role r CROSS JOIN sys_permission p
WHERE r.code IN ('SUPER_ADMIN','SYSTEM_ADMIN','PROPERTY_MANAGER','WY_SB_KZ')
  AND p.code IN ('repair.engineering.view','repair.engineering.handle');
