# 商户用电设备管理 P1 规格

> 状态：待确认 ｜ 目标版本：V118 ｜ 范围：P1（扫码检查 H5 + 异常转商管整改 + 月检提醒）
> 前置：P0（台账 / 导入导出 / 商户联系人 / 归档联动）已完成，迁移 V117

## 1. 目标

设备员工扫描现有铺位二维码，进入「铺位工作台 → 用电安全检查」，按当前商户 + 铺位逐台勾选设备状态并拍照说明；提交后刷新设备最近/下次检查时间，异常自动生成商管整改任务。月检计划按月推送设备课。

## 2. 范围

### 2.1 本期
- 铺位工作台新增「用电安全检查」入口（仅持 `merchant.power.check` 的岗位/管理员可见）
- H5 检查页：`/merchant-power/check?token=xxx`（单铺位）与 `?planId=xxx`（待检铺位清单）
- 逐设备记录：在用 / 闲置 / 异常 + 说明 + 每个异常设备可拍照
- 提交写入 `merchant_power_check`、`merchant_power_check_item`；更新设备 `last_check_at`、`next_check_at`
- 异常聚合生成商管整改任务并推送；复用二维码巡检整改 H5 `/warehouse/rectify/{token}`
- 月检计划：复用 `qr_inspection_plan`（scene=`MERCHANT_POWER`），到期由既有 `QrInspectionService.fireDuePlans` 推设备课
- 照片复用 `OperationFormImageService` 存储（新增 `POWER` 表单类型）

### 2.2 不在本期
- 设备维护记录录入页、备件/维保工单
- 统计看板、逾期报表
- 新巡检/巡场引擎（遵守 AGENTS §3 第 11 条）

## 3. 关键设计决策

### 3.1 整改闭环复用 `qr_inspection_issue`（而不是 `patrol_issue`）
- `patrol_issue.department_id` 指向 `patrol_department`，当前仅有设备课/安保课/保洁课，没有商管；要推商管需另造部门与群绑定。
- `qr_inspection_issue` 原生支持按楼层映射营运（商管）处室、带 `access_token` 与整改 H5 `/warehouse/rectify/{token}`，并有 `QR_INSPECTION_ISSUE` 推送事件。
- V117 已给 `patrol_issue` 预加的 `source_type/source_id/stall_id/merchant_id` 本期不使用，保留不删。

### 3.2 月检计划复用二维码巡检计划表
- `qr_inspection_plan` 支持 `scene + dept_code + day_of_month + push_time`，`fireDuePlans` 每分钟扫描到期计划并推送部门群。
- 新增 scene 常量 `MERCHANT_POWER`，仅扩展 `sceneLabel` 与 `pushPlanCard` 的跳转链接；不新增定时任务。
- V118 预置一条设备课（`PROP_EQ`）月检计划：每月 1 日 09:00，首次提醒取下一个 1 日 09:00。

### 3.3 检查时的商户与设备范围
- 通过 `stall.operation_qr_token` 定位铺位；`stall.current_merchant_id` 为空 → 提示“铺位未绑定商户，无法检查”。
- 只列出该 `merchant_id + stall_id + status=ACTIVE` 的设备；已归档设备不参与。
- 校验提交的每个 `deviceId` 都属于本次范围，禁止跨铺位提交。

## 4. 迁移 V118

文件：`server-spring/energy-management/src/main/resources/db/migration/V118__merchant_power_check.sql`

1. `qr_inspection_issue` 幂等加列（information_schema 判断后再 ALTER）：
   - `source_type VARCHAR(32) NULL`、`source_id BIGINT NULL`、`merchant_id BIGINT NULL`
   - 索引 `idx_qri_source (source_type, source_id)`、`idx_qri_merchant (merchant_id, stall_id)`
2. 权限码 `merchant.power.check`（提交商户用电安全检查，module_code=`merchant-power`，VIEW/EDIT 均按 EDIT，排序 614）
   - 授权角色：`SUPER_ADMIN`、`SYSTEM_ADMIN`、`PROPERTY_MANAGER`、`WY_SB_KZ`、`WY_SB_BZ`
3. 预置月检计划（幂等：`NOT EXISTS` scene=MERCHANT_POWER 且 dept_code=PROP_EQ 且 enabled=1）
   - 首次提醒时间取「下一个 1 日 09:00」，避免迁移部署当下立即推送
   ```sql
   INSERT INTO qr_inspection_plan(scene, dept_code, dept_id, template_id, day_of_month, push_time, enabled, next_due_at)
   SELECT 'MERCHANT_POWER', 'PROP_EQ', d.id, NULL, 1, '09:00', 1,
          <下一个 1 日 09:00>
   FROM sys_department d WHERE d.code='PROP_EQ' AND NOT EXISTS (...);
   ```

## 5. 后端接口

基础路径 `/api/v1/merchant-power`，统一 `ApiResponse<T>`。

| 方法 | 路径 | 权限 | 说明 |
|---|---|---|---|
| GET | `/stalls/{token}/check-form` | merchant.power.check | 返回铺位、商户、联系人、检查人、设备清单与月检计划上下文 |
| POST | `/stalls/{token}/checks` | merchant.power.check | 提交检查 |
| GET | `/checks/due-stalls?planId=` | merchant.power.check | 月检待检铺位（`next_check_at <= NOW()` 或有设备从未检查） |
| POST | `/stalls/{token}/photos` | merchant.power.check | multipart `file` + `fieldCode`，返回 `{id,url,thumbUrl}` |

### 5.1 请求 DTO

`PowerCheckRequest`：
```java
class PowerCheckRequest {
  Long planId;
  String remark;
  List<PowerCheckItemRequest> items; // 每台 ACTIVE 设备一条
}
class PowerCheckItemRequest {
  Long deviceId;
  String result;      // IN_USE / IDLE / ABNORMAL
  String note;        // ABNORMAL 必填
  List<String> photoUrls; // 形如 /api/v1/operations/form-images/{32位hex}
}
```
校验：
- `items` 必须覆盖全部 ACTIVE 设备（缺少提示设备名称）
- `result` 非法直接 400
- `ABNORMAL` 必须 `note` 非空
- 至少一个 `ABNORMAL` 时，本次检查整体至少 1 张照片
- 照片 URL 必须匹配 `/api/v1/operations/form-images/[a-fA-F0-9]{32}`

### 5.2 提交事务
1. 定位铺位与商户，校验 `current_merchant_id` 非空
2. 写 `merchant_power_check`：`check_no = MPC + yyyyMMddHHmmss + 3位随机`，`check_type=MONTHLY`，`checker_id/name` 取当前登录人姓名，`result=PASS|ISSUE`，`issue_count`
3. 写 `merchant_power_check_item`（设备名称快照）
4. 逐设备更新 `last_check_at=now`、`next_check_at=now + cycle_days`、`updated_by`
5. 有异常：聚合为一条 `qr_inspection_issue`
   - 责任处室：铺位楼层映射的 `sys_department(dept_group='OPERATION')`；无映射时取该铺位责任商管 `sys_user.department_id`
   - `source_type='MERCHANT_POWER'`、`source_id=check.id`、`merchant_id`、`stall_id`
   - `items_json`：`[{fieldCode:"device", fieldLabel:设备名, category:"用电安全", answer:说明, photoUrl:首图}]`
   - `access_token` 32 位随机、`deadline_at=now+24h`、`status=PENDING`
   - 推送 `QR_INSPECTION_ISSUE` 到该处室已绑定 webhook；消息含设备清单与整改链接
6. 若传入 `planId`：对应 PENDING 轮次 `record_count+1`，首次提交置 `COMPLETED`（`completed_at=now`）

### 5.3 权限路径
`RequestPermissionResolver` 在现有 `merchant-power` 分支之前增加：
```java
if (path.matches("/api/v1/merchant-power/stalls/[^/]+/check-form")
    || path.matches("/api/v1/merchant-power/stalls/[^/]+/checks")
    || path.matches("/api/v1/merchant-power/stalls/[^/]+/photos")
    || path.startsWith("/api/v1/merchant-power/checks/"))
    return Rule.of("merchant.power.check");
```
`OperationFormImageService.FORM_TYPES` 增加 `POWER`。

## 6. 前端

### 6.1 路由
`src/router/index.ts` 新增公开路由：
```ts
{ path: '/merchant-power/check', name: 'MerchantPowerCheck', component: () => import('@/views/MerchantPowerCheck.vue'), meta: { public: true, title: '商户用电安全检查' } }
```

### 6.2 铺位工作台入口
`OperationStallScan.vue` 在商户分支增加：
- 显示条件：`loggedIn && userStore.hasPermission('merchant.power.check')`
- 文案：「用电安全检查 / 逐台核查商户用电设备」
- 点击跳转 `/merchant-power/check?token=${token}`；`anyAction` 纳入该条件

### 6.3 检查页 `MerchantPowerCheck.vue`
- 顶部：铺位、商户、责任人、检查人、检查时间
- token 模式：设备卡片列表，每台选择「在用 / 闲置 / 异常」；异常展开说明输入与照片上传（每台 ≤3 张）；底部提交
- 照片：`compressImage` → `POST /api/v1/merchant-power/stalls/{token}/photos`（formType 由后端固定 `POWER`、`fieldCode=powerCheck`）；页内预览，禁止新窗口
- planId 模式：显示待检铺位列表（楼层/铺位/商户/待检台数/最近检查），点击「开始检查」跳 `?token=`
- 未登录：提示“登录后办理”，跳登录并回跳
- 铺位未绑定商户：空态提示
- 768px 移动端适配，弹窗/图片不超屏

### 6.4 API
`src/api/merchantPower.ts` 增加：
- `checkForm(token)`
- `submitCheck(token, data)`
- `dueStalls(planId?)`
- `uploadCheckPhoto(token, file)`

## 7. 通知文案

- 月检到期：沿用 `QR_INSPECTION_DUE`，标题「🧾 商户用电检查提醒」，正文含部门、日期、待检铺位数、链接 `/merchant-power/check?planId={id}`。
- 异常整改：`QR_INSPECTION_ISSUE`，正文含铺位、商户、检查人、异常设备数、设备清单、截止时间、整改链接 `/warehouse/rectify/{token}`。

## 8. 验收标准

1. 设备课账号扫码可见「用电安全检查」，无权限账号不可见；直接访问接口返回 403。
2. 检查页列出该商户+铺位全部 ACTIVE 设备，归档设备不出现。
3. 逐台提交后 `merchant_power_check` 1 条、`merchant_power_check_item` N 条；设备 `last_check_at` 更新、`next_check_at = 提交时间 + 周期天数`。
4. 有异常时生成 1 条 `qr_inspection_issue`（source_type=MERCHANT_POWER），推送商管群，整改链接可提交并关闭。
5. 铺位未绑定商户、跨铺位 deviceId、异常无说明均返回明确 400。
6. 月检计划到期向设备课群推送提醒，链接可打开待检铺位清单。
7. `npx vue-tsc --noEmit` 通过；`generate-context.py` + `check-context.py` 0 错误。

## 9. 文件清单

### 新增
- `db/migration/V118__merchant_power_check.sql`
- `merchantpower/controller/MerchantPowerCheckController.java`
- `merchantpower/service/MerchantPowerCheckService.java`
- `merchantpower/service/dto/PowerCheckRequest.java`
- `merchantpower/service/dto/PowerCheckItemRequest.java`
- `merchantpower/service/dto/PowerCheckForm.java`（可用 Map 组装则省略，遵循 DTO 约束）
- `energy-admin/src/views/MerchantPowerCheck.vue`

### 修改
- `security/RequestPermissionResolver.java`
- `operation/OperationFormImageService.java`（FORM_TYPES + POWER）
- `qrinspection/service/QrInspectionService.java`（sceneLabel、pushPlanCard 链接）
- `energy-admin/src/router/index.ts`
- `energy-admin/src/views/OperationStallScan.vue`
- `energy-admin/src/api/merchantPower.ts`
- `docs/ai/modules/merchant-power.md`
- `AGENTS.md`（锚点 V118，实施后）

## 10. 验证与回滚

```bash
cd server-spring/energy-admin && npx vue-tsc --noEmit
python scripts/ai/generate-context.py && python scripts/ai/check-context.py
```
- 本机无 JDK/Maven，后端编译需在有环境处执行 `mvn -q -DskipTests compile`
- 回滚：停用 `merchant.power.check` 授权即可隐藏入口与接口；V118 仅加列/加计划，不删数据
- 不部署生产、不自动提交
