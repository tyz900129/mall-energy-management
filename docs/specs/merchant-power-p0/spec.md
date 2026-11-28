# 商户用电设备管理 P0 规格

> 状态：待确认 ｜ 目标版本：V117 ｜ 范围：P0（台账 + Excel 导入导出 + 商户联系人 + 归档联动 + 默认月检）

## 1. 背景与目标

商户铺位内的自有用电设备（照明、空调、冷柜、加工设备等）目前没有台账，用电安全检查无法按铺位追踪。P0 先建立**可导入、可维护、可归档**的设备台账，并把默认检查周期固化为**月检**，为 P1 的扫码检查、周期计划、异常转整改提供数据基础。

## 2. 范围

### 2.1 本期（P0）
- 商户用电设备台账：新增、编辑、查询、归档（不做物理删除）
- Excel 批量导入 / 导出 / 模板下载
- 商户负责人姓名、电话维护（责任商管可改）
- 默认检查周期 = 月检（30 天），支持季检 / 半年检 / 年检 / 自定义天数
- 归档联动：换商户、商户置为停用（INACTIVE/SUSPENDED）时自动归档
- 数据库预置：用电检查记录表、逐设备检查结果表、维护记录表（P1 使用）；巡检类型/表单模板
- 权限码、菜单、路径权限映射

### 2.2 不在本期（P1/P2）
- 铺位二维码工作台改造、设备员工扫码检查 H5、现场照片上传
- 周期计划自动生成检查任务、企业微信推送
- 异常自动转巡场问题（patrol_issue）并推商管
- 维护到期提醒、统计看板

## 3. 数据模型（V117）

### 3.1 merchant_power_device（设备台账）
| 字段 | 类型 | 说明 |
|---|---|---|
| id | BIGINT PK AUTO_INCREMENT | |
| merchant_id | BIGINT NOT NULL | 商户 |
| stall_id | BIGINT NOT NULL | 铺位（多铺位商户按铺位分别建账） |
| device_name | VARCHAR(128) NOT NULL | 设备名称 |
| device_type | VARCHAR(32) NOT NULL DEFAULT 'OTHER' | LIGHTING/AC/REFRIGERATION/COOKING/DISPLAY/OTHER |
| brand | VARCHAR(64) | 品牌 |
| model | VARCHAR(64) | 型号 |
| rated_power_kw | DECIMAL(10,3) | 单台额定功率 kW |
| quantity | INT NOT NULL DEFAULT 1 | 数量 |
| check_cycle | VARCHAR(16) NOT NULL DEFAULT 'MONTHLY' | MONTHLY/QUARTERLY/HALF_YEARLY/YEARLY/CUSTOM |
| cycle_days | INT NOT NULL DEFAULT 30 | 实际间隔天数 |
| last_check_at | DATETIME(3) | 最近检查时间 |
| next_check_at | DATETIME(3) | 下次检查时间 |
| status | VARCHAR(16) NOT NULL DEFAULT 'ACTIVE' | ACTIVE/ARCHIVED |
| archived_at | DATETIME(3) | |
| archive_reason | VARCHAR(255) | |
| remark | VARCHAR(500) | |
| created_by / updated_by | VARCHAR(64) | 人员姓名或系统 |
| created_at / updated_at | DATETIME(3) | |

索引：`(merchant_id,status)`、`(stall_id,status)`、`(next_check_at,status)`。

### 3.2 merchant_power_check（用电检查单，P1 写入）
id、check_no（唯一）、merchant_id、stall_id、plan_id、task_id、period_key、check_type、checker_id、checker_name、checked_at、result(PASS/ISSUE)、issue_count、photo_urls_json、remark、created_at。
索引：`(merchant_id,checked_at)`、`(stall_id,period_key)`。

### 3.3 merchant_power_check_item（逐设备结果）
id、check_id、device_id、device_name（快照）、result(IN_USE/IDLE/ABNORMAL)、note、photo_urls_json、created_at。索引 `(check_id)`。

### 3.4 merchant_power_maintenance_log（维护记录）
id、device_id、merchant_id、stall_id、log_type(ROUTINE/REPAIR)、maintained_at、maintainer、content、photo_urls_json、created_at。索引 `(device_id,maintained_at)`。

### 3.5 patrol_issue 扩展
新增 `source_type VARCHAR(32)`、`source_id BIGINT`、`stall_id BIGINT`、`merchant_id BIGINT` 及索引 `(source_type,source_id)`、`(merchant_id,stall_id)`。仅加列，不改既有数据。

### 3.6 预置数据
- inspection_type：`MERCHANT_POWER / 商户用电安全检查 / STALL`
- inspection_template：`商户用电安全检查表`，fields_json 含 7 个检查项（配电箱外观、线路私拉乱接、插座过载、大功率设备回路、接地、周边易燃物、其他隐患），controlType=RADIO，选项 正常/异常
- 不预置 inspection_plan 行（当前计划表含 owner_type 等必填约束，改由 P1 在铺位工作台按需创建月检计划）

## 4. 后端接口

基础路径 `/api/v1/merchant-power`。

| 方法 | 路径 | 权限 | 说明 |
|---|---|---|---|
| GET | /devices | merchant.power.view | 分页：keyword、merchantId、stallId、deviceType、status(默认 ACTIVE)、dueSoon、pageNum、pageSize |
| GET | /devices/{id} | merchant.power.view | 详情 |
| POST | /devices | merchant.power.manage | 新增；校验商户 ACTIVE、铺位存在且 current_merchant_id 为空或等于商户 |
| PUT | /devices/{id} | merchant.power.manage | 编辑；不允许修改 merchant_id/stall_id（需换铺则归档后重建） |
| POST | /devices/{id}/archive | merchant.power.manage | 归档，body `{reason}`，二次确认由前端完成 |
| GET | /devices/export | merchant.power.import | 按当前筛选导出 xlsx |
| GET | /devices/import-template | merchant.power.import | 下载导入模板 xlsx |
| POST | /devices/import | merchant.power.import | multipart `file`，返回 successCount/failureCount/errors(≤100) |
| GET | /merchants | merchant.power.view | 商户下拉（ACTIVE），返回 id/code/name/contactName/contactPhone/stallCount |
| GET | /stalls?merchantId= | merchant.power.view | 商户当前铺位下拉（current_merchant_id=商户） |
| PATCH | /merchants/{merchantId}/contact | merchant.power.contact.manage 或 merchant.power.manage | body contactName/contactPhone；非管理员须为该商户任一在用铺位的责任商管 |

返回统一 `ApiResponse<T>`；分页返回 `{records,total,size,current}`；时间一律 `yyyy-MM-dd HH:mm:ss`。

## 5. 权限与授权

新增权限码：
- `merchant.power.view` 查看商户用电设备台账
- `merchant.power.manage` 维护设备台账与归档
- `merchant.power.import` 导入导出
- `merchant.power.contact.manage` 维护商户负责人信息

授权：
- view/manage/import：SUPER_ADMIN、SYSTEM_ADMIN、PROPERTY_MANAGER、WY_SB_KZ
- contact.manage：上述角色 + APPLICANT（责任商管）
- 菜单 `merchant-power:devices` 授予 SUPER_ADMIN、SYSTEM_ADMIN、PROPERTY_MANAGER、WY_SB_KZ

`RequestPermissionResolver` 在通用 `/api/v1/merchants` 规则之前增加：
```java
if (path.startsWith("/api/v1/merchant-power/")) {
    if (path.endsWith("/export") || path.endsWith("/import") || path.endsWith("/import-template"))
        return Rule.of("merchant.power.import");
    if (path.contains("/merchants/") && path.endsWith("/contact"))
        return Rule.of("merchant.power.contact.manage", "merchant.power.manage");
    return read ? Rule.of("merchant.power.view") : Rule.of("merchant.power.manage");
}
```

## 6. 页面

路由 `/merchant-power/devices`，菜单分组「商户用电管理」→「设备台账」，权限 `merchant.power.view`。

页面结构：
1. 页头：标题、说明、按钮「下载模板」「导入Excel」「导出Excel」「新增设备」
2. 筛选：关键词（设备名/商户/铺位）、设备类型、状态（在用/已归档）、即将到期（30 天内）
3. 表格：设备名称、类型、商户（代码+名称）、铺位、功率×数量、检查周期、最近检查、下次检查（≤7 天红色标签）、状态、操作（编辑/归档/联系人）
4. 设备表单弹窗：商户（可搜索）→ 铺位（联动）→ 设备名称/类型/品牌/型号/功率/数量/检查周期/最近检查时间/备注
5. 商户联系人弹窗：商户名称只读，负责人姓名、电话可编辑（按权限）
6. 导入结果弹窗：成功/失败数 + 错误明细
7. 归档二次确认（ElMessageBox.confirm）
8. 移动端 768px 适配，表格横向滚动，弹窗宽度不超过屏幕

## 7. 归档联动规则

- 设备归档：status=ARCHIVED，记录 archived_at / archive_reason，不删除检查历史
- 铺位换商户（StallService.update / setCurrentMerchant 中 current_merchant_id 变化）：归档旧商户在该铺位的全部 ACTIVE 设备
- 商户置为 INACTIVE/SUSPENDED（MerchantService.update）：归档该商户全部 ACTIVE 设备
- 商户恢复 ACTIVE 不自动恢复设备，需重新录入（符合“新商户入驻重新录入”）

## 8. 导入导出格式

表头：
`商户代码* | 铺位编码* | 设备名称* | 设备类型 | 品牌 | 型号 | 额定功率(kW) | 数量 | 检查周期 | 最近检查时间 | 下次检查时间 | 备注`

规则：
- 商户代码必须为 6 位数字且商户存在；铺位编码必须存在；铺位 current_merchant_id 非空时必须等于商户
- 设备类型中文/英文均可，默认 OTHER；检查周期中文/英文均可，默认「月检」= 30 天
- 时间支持 `yyyy-MM-dd HH:mm:ss` 与 `yyyy-MM-dd`
- 以 `(merchant_id, stall_id, device_name, ACTIVE)` 为业务键：存在则更新，不存在则新增
- 下次检查时间未填时按最近检查时间（未填取当前时间）+ 周期天数计算
- 单行失败不中断，错误明细最多返回 100 条

## 9. 约束与兼容

- 遵守 AGENTS.md：Flyway 只新增 V117；接口登记权限；不新增巡检引擎；不部署生产
- 不改动现有 `stall_device`（平台能耗设备）语义
- 不改动 inspection 引擎代码，仅预置类型/模板
- 接口使用 DTO，不新增 Map 入参
- 操作人展示姓名（display_name），不回退 username

## 10. 验收标准

1. V117 在空库与现有库均可成功执行一次；4 张新表、patrol_issue 4 列、4 个权限码、1 个菜单、1 个巡检类型/模板存在
2. 管理员可新增设备，按商户+铺位查询、编辑、归档；归档后不出现在默认列表
3. 导入 10 行（含 1 行错误）返回 9 成功、1 失败及行号原因；重复导入不产生重复台账
4. 导出文件可再次导入且业务键不重复
5. 责任商管仅能修改自己负责商户的联系人；越权返回 403
6. 铺位换商户后旧商户该铺位设备自动归档；商户停用后其设备全部归档
7. 新设备默认检查周期为月检，下次检查时间 = 当前时间 + 30 天
8. 前端 `npx vue-tsc --noEmit` 通过；`generate-context.py` + `check-context.py` 0 错误

## 11. 风险与回滚

- 现有铺位 `current_merchant_id` 可能为空：导入/新增允许，页面提示“铺位未绑定商户”
- 权限码新增后需重新登录/刷新权限缓存
- 回滚：停用菜单与角色授权即可隐藏功能；数据表保留，不执行 DROP
- 不修改已应用迁移；如需调整新增 V118

## 12. 文件清单

### 新增（后端）
- `server-spring/energy-management/src/main/resources/db/migration/V117__merchant_power_device.sql`
- `com/wanyuecity/energy/merchantpower/entity/MerchantPowerDevice.java`
- `.../entity/MerchantPowerCheck.java`
- `.../entity/MerchantPowerCheckItem.java`
- `.../entity/MerchantPowerMaintenanceLog.java`
- `.../mapper/MerchantPowerDeviceMapper.java`
- `.../mapper/MerchantPowerCheckMapper.java`
- `.../mapper/MerchantPowerCheckItemMapper.java`
- `.../mapper/MerchantPowerMaintenanceLogMapper.java`
- `.../service/MerchantPowerDeviceService.java`
- `.../service/MerchantPowerExcelService.java`
- `.../service/dto/PowerDeviceRequest.java`
- `.../service/dto/PowerDeviceView.java`
- `.../service/dto/PowerDeviceImportResult.java`
- `.../service/dto/MerchantContactRequest.java`
- `.../controller/MerchantPowerDeviceController.java`

### 新增（前端）
- `server-spring/energy-admin/src/api/merchantPower.ts`
- `server-spring/energy-admin/src/views/MerchantPowerDevices.vue`

### 修改
- `server-spring/energy-management/src/main/java/com/wanyuecity/energy/security/RequestPermissionResolver.java`
- `.../stall/service/StallService.java`（换商户归档）
- `.../merchant/service/MerchantService.java`（停用归档）
- `server-spring/energy-admin/src/router/menu.ts`
- `server-spring/energy-admin/src/router/index.ts`
- `AGENTS.md`（锚点版本 V117，若用户同意）
- `docs/ai/modules/merchant-power.md`（新建模块卡，按 §7 规则）

## 13. 验证步骤

1. `cd server-spring/energy-admin && npx vue-tsc --noEmit`
2. `python scripts/ai/generate-context.py && python scripts/ai/check-context.py`
3. 后端有 Maven 环境时：`mvn -q -DskipTests compile`
4. 人工冒烟：新增设备 → 导出 → 改一行导入 → 查询/编辑/归档 → 联系人越权校验
5. 不执行部署；上线步骤单独输出
