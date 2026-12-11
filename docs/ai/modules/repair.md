# 报修管理（repair）

## 代码位置

- 后端：`server-spring/energy-management/src/main/java/com/wanyuecity/energy/repair/`
  - `controller/`：`RepairPublicController`（免登录提交）、`RepairTicketController`（工单操作）、`RepairStatsController`（统计）、`RepairConfigController`（配置 + 入口二维码）、`RepairUploadController`（图片上传/读取）
  - `service/`：`RepairTicketService`（状态机）、`RepairStatsService`、`RepairConfigService`、`RepairAttachmentService`
- 前端：`src/views/repair/`：`RepairSubmit.vue`（免登录 `/repair/submit`，支持 `?stallId=&deptId=&merchantId=`）、`RepairDashboard.vue`、`RepairTickets.vue`、`RepairStats.vue`、`RepairConfig.vue`
- 菜单：`src/router/menu.ts` 的 `repair-management`；路由 `src/router/index.ts`

## 表 / 迁移

- V119：`repair_ticket`、`repair_ticket_log`、`repair_ticket_keyword`、`repair_keyword_dict`、`repair_video_rule`、`repair_custom_location`；并给 `merchant` / `stall` 补 `merchant_type`
- 工单流水动作：`submit / assign / claim / accept / start / arrive / close / reject`（`reject`=驳回回到待抢单）

## 接口

| 方法 | 路径 | 权限 |
|---|---|---|
| POST | `/api/v1/repair/public/pre-check` | 公开（仅预检视频/危险词） |
| POST | `/api/v1/repair/tickets/submit` | `repair.create`；报修人姓名/电话强制取登录账号 |
| GET | `/api/v1/repair/tickets/{id}` | `repair.view`；工单详情（企业微信推送链接 `?ticketId=` 打开用） |
| GET | `/api/v1/repair/tickets/mine` | `repair.create`；当前登录人提交的报修记录（最多 50 条） |
| GET | `/api/v1/repair/tickets/my-tasks` | `repair.claim/accept`；维修工进行中任务 + 今日已完成 |
| GET | `/api/v1/repair/tickets/engineering` | `repair.engineering.view`；工程跟进中的工单 |
| POST | `/api/v1/repair/tickets/{id}/engineering-close` | `repair.engineering.handle`；工程专员提交处置结果 |
| GET | `/api/v1/repair/tickets` | `repair.view` |
| POST | `/tickets/{id}/claim` | `repair.claim` |
| POST | `/tickets/{id}/assign` | `repair.assign` |
| POST | `/tickets/{id}/accept`、`/start`、`/arrive` | `repair.accept` |
| POST | `/tickets/{id}/reject` | `repair.reject` |
| POST | `/tickets/{id}/close` | `repair.close` |
| GET | `/api/v1/repair/dashboard`、`/stats/*` | `repair.stats.view` |
| GET | `/api/v1/repair/stats/by-dept` | `repair.stats.view`；按部门/商户名称分组，每行附 `sources`（铺位扫码/商户扫码/公共区域）来源分布 |
| GET | `/api/v1/repair/stats/video-self-help` | `repair.stats.view`；视频观看/解决次数、解决率与各视频明细（`repair_video_feedback`） |
| CRUD | `/api/v1/repair/config/video-rules`、`/keywords`、`/locations` | 读 `repair.config.view` / 写 `repair.config.manage` |
| GET | `/api/v1/repair/public/entry-options` | 公开，返回楼层列表 + 启用的自定义位置 |
| GET | `/api/v1/repair/public/board` | 公开，排队概况：待维修/处理中数量 + 处理中「脱敏维修员 → 单号」 |
| POST | `/api/v1/repair/config/video-upload` | `repair.config.manage`，上传教学视频（≤200MB，MP4/WebM/MOV） |
| GET | `/api/v1/repair/videos/{id}` | 公开，播放教学视频 |
| POST | `/api/v1/repair/public/video-feedback` | 公开，记录视频是否解决（V121 `repair_video_feedback`） |
| GET | `/api/v1/repair/public/track?ticketNo=&phoneLast4=` | 公开，查自己进度：状态、排队位次、脱敏姓名、时间线 |
| GET | `/api/v1/repair/config/floor-qr?floor=` | `repair.config.view`，按楼层生成公共区域报修码 PNG |
| POST | `/api/v1/upload`、GET `/api/v1/repair/attachments/{id}` | 公开 |

## 状态机

`pending →（claim 抢单 / assign 派单→assigned）→ accepted →（start）→ processing → closed`

- `arrive` 到场签到：仅当前指派人，`accepted/processing` 且未签到时一次
- `reject` 驳回：非 closed 均可，退回 `pending` 并清空指派人/派单/接单/开始/签到时间
- `claim` 用乐观锁 `WHERE status='pending' AND assignee_user_id IS NULL`

## 关键约束

- 危险词命中后必须 `dangerAcknowledged=true` 才允许提交（后端兜底）。
- 关键词词典 `keyword` 唯一；视频规则按 `enabled=1` + `sort` 匹配推荐。
- 免登录接口两层放行：`SecurityConfig` permitAll + `RequestPermissionResolver` 返回 `PUBLIC`。
- 报修入口分三类：① 铺位码——复用现有 `/operation/stall/{token}` 落地页内「我要报修」，跳 `/repair/submit?token=xxx`；② 公共区域码——按楼层生成，跳 `/repair/submit?floor=xxx`；③ 通用入口 `/repair/entry`（选楼层 + 自定义位置），可挂企微菜单。均不单独发铺位码。
- 报修页需登录（`repair.create`），不再匿名提交；姓名/电话取账号，账号无手机号时禁止提交。V120 已把 `repair.create` 授给注册默认角色 `VIEWER`。
- 配置路径在 Resolver 中先于通用 `/api/v1/repair` 规则匹配，避免落到工单读写权限。
- 权限授给 SUPER_ADMIN、SYSTEM_ADMIN、PROPERTY_MANAGER、WY_SB_KZ、WY_SB_BZ（见 V119）。

## 已知未做（待排期）

- 转单 `reassign`、满意度评价、超时升级（`escalation_level` 字段已留）
- 公共区域码目前单张下载，未做批量 ZIP；通用入口未挂企微工作台菜单
- 排队概况卡片内嵌在报修表单顶部，10 秒轮询；`/repair/status` 为「我的报修」，展示当前登录人提交的记录与处理状态
- 到场签到与开始处理合并：`start` 时若未签到则写入 `arrived_at`，前端只保留「开始处理」按钮
- 完成工单必须选处置结果：`DONE` 已完成维修 / `OUT_OF_SCOPE` 不在服务范围已沟通商户自行处理 / `TRANSFER_ENGINEERING` 移交工程；移交后状态为 `engineering`，由工程跟进页处理（V122 新增 `resolution_type` 与权限码 `repair.engineering.view/handle`）
- 后端统一 `LocalDateTime` 输出 `yyyy-MM-dd HH:mm:ss`（`config/JacksonConfig`）
- 教学视频匹配后自动全屏播放，播放后收集「已解决/继续报修」，结果落 `repair_video_feedback`
- 上传全局上限已调到 200MB（`spring.servlet.multipart`）
- 报修推送一律带绝对链接 `{public-base-url}/repair/tickets?ticketId={id}`，企业微信内可直接打开工单抽屉，抽屉内可抢单/接单/签到/开始/完成/驳回（按权限码显隐）
- `repair_custom_location` 目前为空数据，需在「报修配置」页维护

## 测试

```bash
mvn -Dtest=Repair*Test test
```

## 最后核对

2026-12-04 / feat/full-tree-20261128（补到场签到、驳回、配置管理、入口二维码）
