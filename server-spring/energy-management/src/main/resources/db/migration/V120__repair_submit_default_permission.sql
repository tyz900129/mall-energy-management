-- 注册默认角色（VIEWER）开通报修提交权限：新注册用户可登录后提交报修
INSERT INTO sys_role_permission (role_id, permission_id)
SELECT r.id, p.id
FROM sys_role r
JOIN sys_permission p ON p.code = 'repair.create'
WHERE r.code = 'VIEWER'
  AND NOT EXISTS (
    SELECT 1 FROM sys_role_permission rp WHERE rp.role_id = r.id AND rp.permission_id = p.id
  );
