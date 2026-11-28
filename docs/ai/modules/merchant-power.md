# 模块：商户用电设备

> P0 台账与导入导出；P1 扫码检查、异常转商管整改、月检提醒。

- 后端：`server-spring/energy-management/src/main/java/com/wanyuecity/energy/merchantpower/`
  - Controller：`merchantpower/controller/MerchantPowerDeviceController.java`、`MerchantPowerCheckController.java`
  - Service：`merchantpower/service/MerchantPowerDeviceService.java`、`MerchantPowerExcelService.java`、`MerchantPowerCheckService.java`
  - 定时任务：不新增；月检复用 `QrInspectionService.fireDuePlans`（scene=`MERCHANT_POWER`，设备课 `PROP_EQ`）
- 前端：`server-spring/energy-admin/src/views/MerchantPowerDevices.vue`、`MerchantPowerCheck.vue`；`src/api/merchantPower.ts`
- 权限码前缀：`merchant.power.*`
- 表：`merchant_power_device`、`merchant_power_check`、`merchant_power_check_item`、`merchant_power_maintenance_log`
- 迁移：`V117__merchant_power_device.sql`、`V118__merchant_power_check.sql`
- 附件：检查照片复用 `OperationFormImageService`（formType=`POWER`），存 `operation-form-images` 目录

## 关键不变量

1. 台账维度 = 商户 + 铺位；一个商户多铺位分别建账，两铺位合并经营也按铺位分别录入。
2. 设备只归档（`ACTIVE → ARCHIVED`），不物理删除；历史检查记录保留。
3. 设备默认检查周期为月检（MONTHLY / 30 天）；季检 90、半年检 180、年检 365，自定义 1–3650 天。
4. `next_check_at` 未手工填写时 = `last_check_at`（为空取当前时间）+ `cycle_days`。
5. 铺位换商户、铺位撤柜、商户停用/撤柜时，自动归档对应 ACTIVE 设备；恢复经营不自动恢复。
6. 新增/编辑校验铺位 `current_merchant_id` 为空或等于所选商户；不允许直接改商户/铺位，需归档后重建。
7. 商户负责人姓名/电话存 `merchant.contact_name/contact_phone`；责任商管可改，服务层按 `operation_merchant_responsibility` 校验数据范围。
8. 导入以 `(merchant_id, stall_id, device_name, ACTIVE)` 为业务键 upsert，重复导入不产生重复台账。
9. 扫码检查只针对铺位当前商户的 ACTIVE 设备；必须逐台提交，提交后刷新 `last_check_at/next_check_at`。
10. 检查异常统一写 `qr_inspection_issue`（`source_type=MERCHANT_POWER`、`source_id=check.id`），按楼层映射商管处室并推送整改链接；不写 `patrol_issue`。

## 已知坑

- 老数据铺位 `current_merchant_id` 可能为空：允许建账，但页面会提示未绑定商户，检查接口返回 400。
- `stall_device` 是平台能耗采集设备，与本模块商户自有用电设备无关，勿混用。
- 权限码新增后需重新登录或刷新权限缓存，否则菜单与接口 403。
- 导入模板表头顺序固定，调整需同步 `MerchantPowerExcelService.HEADERS`。
- 月检推送依赖 `sys_department_webhook` 中 `PROP_EQ` 的主群绑定与 `QR_INSPECTION_DUE` 事件订阅；缺失时只记录日志不推送。
- 商管处室映射依赖 `ops_patrol_dept_floor` + `sys_department.dept_group='OPERATION'`；无映射时回退责任商管部门。

## 测试

```bash
mvn -Dtest=MerchantPower*Test test
```

## 最后核对

2026-11-22 / main（工作区未提交）
