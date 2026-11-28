# 商户用电设备管理 P1 任务清单

> 依赖：spec.md 已确认 ｜ 迁移版本 V118 ｜ 不部署生产、不自动提交

## T1 迁移 V118
- [x] `qr_inspection_issue` 幂等加 `source_type/source_id/merchant_id` + 2 索引
- [x] 权限码 `merchant.power.check` 并授权 SUPER_ADMIN/SYSTEM_ADMIN/PROPERTY_MANAGER/WY_SB_KZ/WY_SB_BZ
- [x] 预置设备课月检计划（scene=MERCHANT_POWER，PROP_EQ，每月 1 日 09:00）
- 完成标准：脚本幂等，空库与现有库均可执行

## T2 照片上传复用
- [x] `OperationFormImageService.FORM_TYPES` 增加 `POWER`
- [x] 新增 `POST /api/v1/merchant-power/stalls/{token}/photos`，内部调用既有上传服务
- 完成标准：返回 `{id,url,thumbUrl}`，非法 token/类型返回 400

## T3 检查读取接口
- [x] `GET /api/v1/merchant-power/stalls/{token}/check-form`
- [x] 返回铺位、商户/联系人、检查人、ACTIVE 设备清单、planId 上下文
- [x] 未绑定商户返回明确 400
- 完成标准：设备只含当前商户+铺位 ACTIVE

## T4 检查提交
- [x] DTO：`PowerCheckRequest`、`PowerCheckItemRequest`
- [x] 校验：覆盖全部设备、result 合法、异常必填说明、至少 1 张照片、照片 URL 白名单
- [x] 写 `merchant_power_check` + `merchant_power_check_item`
- [x] 更新设备 `last_check_at`、`next_check_at`、`updated_by`
- [x] planId 时更新轮次（record_count/COMPLETED）
- 完成标准：事务内完成，异常不产生半成品数据

## T5 异常转商管整改
- [x] 楼层 → 营运处室映射；无映射回退责任商管部门
- [x] 生成 `qr_inspection_issue`（source_type=MERCHANT_POWER、source_id=checkId、merchant/stall）
- [x] 推送 `QR_INSPECTION_ISSUE` 至处室 webhook，含设备清单与 `/warehouse/rectify/{token}`
- 完成标准：整改 H5 可读取并提交闭环

## T6 月检待检清单
- [x] `GET /api/v1/merchant-power/checks/due-stalls?planId=`
- [x] 按铺位聚合 `next_check_at <= NOW()` 或从未检查的 ACTIVE 设备
- [x] `QrInspectionService.sceneLabel` 增加 MERCHANT_POWER
- [x] `pushPlanCard` 对 MERCHANT_POWER 使用 `/merchant-power/check?planId=`
- 完成标准：计划到期推送链接可直接打开待检清单

## T7 前端
- [x] `src/api/merchantPower.ts` 增加 checkForm/submitCheck/dueStalls/uploadCheckPhoto
- [x] 新增 `src/views/MerchantPowerCheck.vue`（token 模式 + planId 模式）
- [x] `router/index.ts` 增加公开路由 `/merchant-power/check`
- [x] `OperationStallScan.vue` 增加「用电安全检查」入口与 `anyAction`
- 完成标准：权限驱动显示；768px 适配；照片页内预览；时间 `yyyy-MM-dd HH:mm:ss`

## T8 权限与文档
- [x] `RequestPermissionResolver` 增加 check 路径规则
- [x] 更新 `docs/ai/modules/merchant-power.md` 与 AGENTS 锚点 V118
- [x] `python scripts/ai/generate-context.py` + `check-context.py`
- [x] `npx vue-tsc --noEmit`
- 完成标准：0 错误；汇总改动等待确认

## 不在本期
- 维保记录页、备件工单、统计看板、逾期报表
