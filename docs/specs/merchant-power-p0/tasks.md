# 商户用电设备管理 P0 任务清单

> 依赖：spec.md 已确认 ｜ 迁移版本 V117 ｜ 不部署生产、不自动提交

## T1 数据库迁移 V117
- [x] 新建 `V117__merchant_power_device.sql`
- [x] 建 4 表：merchant_power_device / merchant_power_check / merchant_power_check_item / merchant_power_maintenance_log（IF NOT EXISTS）
- [x] patrol_issue 幂等加列 source_type/source_id/stall_id/merchant_id + 2 个索引
- [x] 新增 4 个权限码并授权（SUPER_ADMIN/SYSTEM_ADMIN/PROPERTY_MANAGER/WY_SB_KZ；contact 另授 APPLICANT）
- [x] 新增菜单 merchant-power + merchant-power:devices，并授予角色
- [x] 预置 inspection_type=租 MERCHANT_POWER、模板「商户用电安全检查表」
- 完成标准：脚本幂等、可空库执行，编号顺延 V117

## T2 后端实体与 Mapper
- [x] MerchantPowerDevice / MerchantPowerCheck / MerchantPowerCheckItem / MerchantPowerMaintenanceLog
- [x] 四个 BaseMapper
- [x] 设备分页视图查询（联 merchant/stall，返回商户代码/名称、铺位编码/名称、责任人姓名）
- 完成标准：编译期字段与表一致，无 Map 入参

## T3 台账服务与接口
- [x] `MerchantPowerDeviceService`：分页、详情、新增、编辑、归档、商户/铺位下拉、联系人 PATCH
- [x] 新增/编辑校验：商户 ACTIVE；铺位存在；current_merchant_id 为空或等于商户；功率/数量/周期合法
- [x] 周期换算：MONTHLY=30、QUARTERLY=90、HALF_YEARLY=180、YEARLY=365、CUSTOM 用 cycleDays；next_check_at = last_check_at + cycle_days
- [x] 联系人权限：管理员或 merchant.power.manage 直接通过；否则查询 operation_merchant_responsibility 校验责任商管
- [x] `MerchantPowerDeviceController` 全部接口
- 完成标准：接口路径/参数与 spec §4 一致，统一 ApiResponse

## T4 Excel 导入导出
- [x] `MerchantPowerExcelService.export`：按筛选导出，表头与 spec §8 一致
- [x] `MerchantPowerExcelService.template`：带示例行和中文表头
- [x] `MerchantPowerExcelService.importFile`：逐行校验、upsert、错误明细 ≤100
- 完成标准：10 行含 1 错 → 9 成功 1 失败；重复导入不新增重复台账

## T5 权限路径与归档联动
- [x] RequestPermissionResolver 增加 `/api/v1/merchant-power/` 规则（置于 merchants 规则前）
- [x] StallService.update / setCurrentMerchant：current_merchant_id 变化时归档旧商户该铺位 ACTIVE 设备
- [x] MerchantService.update：status 变为 INACTIVE/SUSPENDED 时归档该商户全部 ACTIVE 设备
- 完成标准：换商户、停用商户后设备自动 ARCHIVED，历史保留

## T6 前端台账页
- [x] `src/api/merchantPower.ts`：分页/详情/新增/编辑/归档/导入/导出/模板/商户/铺位/联系人
- [x] `src/views/MerchantPowerDevices.vue`：页头、筛选、表格、表单弹窗、联系人弹窗、导入结果、归档确认
- [x] `menu.ts` 增加「商户用电管理 / 设备台账」
- [x] `router/index.ts` 增加 `/merchant-power/devices`（permission: merchant.power.view）
- [x] 768px 移动端适配；时间格式统一 `yyyy-MM-dd HH:mm:ss`
- 完成标准：vue-tsc 0 错误；按钮按权限码显示/隐藏

## T7 文档与校验
- [x] 新建 `docs/ai/modules/merchant-power.md` 并在 AGENTS.md §6 登记
- [x] AGENTS.md 锚点版本更新为 V117
- [x] `python scripts/ai/generate-context.py`
- [x] `python scripts/ai/check-context.py`（0 错误）
- [x] 汇总改动与人工冒烟步骤，等待用户确认后再提交/部署

## 不在本期
- 扫码检查 H5、现场照片上传、周期计划自动生成、异常转 patrol_issue、维护到期推送、统计看板（P1/P2）
