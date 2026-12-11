# 项目规则

本仓库的 AI 协作规则主源是根目录 `AGENTS.md`（优先级：用户明确指令 > 代码事实 > `AGENTS.md` > `docs/ai/` > `README`），修改代码前必须先读。

1. 不自动 commit / push；不部署生产；不修改线上数据库。
2. 新增接口必须在 `security/RequestPermissionResolver` 登记权限码，未登记默认 403。
3. 功能鉴权一律用权限码，禁止硬编码角色名；仅数据范围/身份场景可判角色，且必须写注释说明原因；不得恢复部门权限裁剪。
4. 部署前必须备份：全库 mysqldump（`--single-transaction`、gzip、校验 `gzip -t` 与表数一致）+ 保留回滚锚点（旧镜像 tag/ID、旧 war、`docker-compose.yml` 备份）；回滚命令须在上线前写好。无备份不得部署，备份失败即停止。
5. 模块细节按 `AGENTS.md` §6 路由到 `docs/ai/modules/` 对应模块卡。
6. 代码风格与参考文件见 `AGENTS.md` §4。
7. 文档与代码冲突时，以代码为准，并同步修正文档。
