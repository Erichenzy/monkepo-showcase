# 存档与连续移动

## 一条路线，两次写入

示例地图宽 7 格、高 5 格，左上角为 (0, 0)。从 (0, 4) 连续输入上、上、右、右，终点是 (2, 2)。下面的时间线假定后面三次按键都发生在第一次响应之前。

| 事件 | 浏览器显示 | 已确认的存档 | 发出的请求 |
| --- | --- | --- | --- |
| 创建存档 | (0, 4) | v1 · 0 步 | PUT /api/save |
| 上 | (0, 3) | v1 · 0 步 | POST /api/moves · v1 · UP |
| 上、右、右 | (2, 2) | v1 · 0 步 | 本地排队 |
| 收到第一次响应 | (2, 2) | v2 · 1 步 | POST /api/moves · v2 · UP, RIGHT, RIGHT |
| 收到第二次响应 | (2, 2) | v3 · 4 步 | 无 |

只计算移动请求。四次单步提交的最终版本为 v5，合并后的最终版本为 v3。两种方式的坐标、累计步数和通关状态一致。若网络很快或输入较慢，四次按键也可能发出四次请求。

## API 约定

JSON 字段使用小驼峰，时间戳为 Unix 毫秒。账号名限 3 至 24 个英文字母、数字或下划线，登录时统一转为小写。密码至少 8 个字符，UTF-8 编码后最多 72 字节。

| 方法和路径 | 请求体 | 返回 |
| --- | --- | --- |
| POST /api/auth/register | `{"username":"...","password":"..."}` | 201，账号名 |
| POST /api/auth/login | 同上 | 200，账号名、token、expiresAt |
| POST /api/auth/logout | 无 | 204 |
| GET /api/world | 无 | 地形、起点、终点、每批上限 |
| PUT /api/save | `{"version":0}` | 创建进度。重置已有进度时传当前版本 |
| GET /api/save | 无 | 读取当前进度，新账号未开局时返回 404 |
| POST /api/moves | `{"version":1,"direction":"UP"}` 或 `{"version":2,"directions":["UP","RIGHT","RIGHT"]}` | 提交整批方向，返回新的权威进度 |

退出登录、存档和移动接口均要求请求头 `Authorization: Bearer <token>`。方向仅支持 UP、DOWN、LEFT、RIGHT。一次提交只能使用一种方向字段，最多 8 步。

成功的存档响应示例

```json
{"position":{"x":2,"y":2},"version":3,"finished":false,"steps":4}
```

## 从请求到数据库

1. [Auth](../src/main/java/game/monkepo/Auth.java) 用 BCrypt 验证密码。每次登录都发放新的随机令牌，服务端只保存令牌摘要与过期时间。旧会话随即失效。
2. [GameController](../src/main/java/game/monkepo/GameController.java) 校验请求字段。[Adventure](../src/main/java/game/monkepo/Adventure.java) 在写事务内用 `SELECT ... FOR UPDATE` 锁定玩家行，防止另一个会话在校验后、提交前替换令牌。
3. 服务端读取数据库中的位置，在内存中逐格执行方向指令。任一步越界、撞墙或越过终点，整批失败，存档保持原样。
4. [SaveMapper](../src/main/java/game/monkepo/SaveMapper.java) 通过 `WHERE username = ? AND revision = ?` 限定更新范围。一次成功提交只增加一个版本，累计步数按实际路径长度增加。两个写请求携带同一版本时，只有一个能成功。

## 异常与恢复

| 情况 | 处理 |
| --- | --- |
| 400 参数无效 | 修正请求。客户端不能提交任意坐标或步数 |
| 401 会话失效 | 重新登录。可在另一个浏览器窗口使用同一账号复现 |
| 409 版本冲突或已通关 | 读取最新进度，再决定是否继续或重置 |
| 422 路径无效 | 整批拒绝，保留最后一次成功保存的位置 |
| 响应中途丢失 | 写入可能已经成功。重新读取存档，不自动重发这次移动 |

## 存储与边界

[表结构](../src/main/resources/schema.sql) 只包含两张示例表。默认 H2 文件库位于本机的 `data/` 目录。使用独立的 MySQL 兼容数据库时，设置 `SPRING_PROFILES_ACTIVE=mysql`、`DB_URL`、`DB_USER` 和 `DB_PASSWORD`，再按 README 启动。只使用专门的示例库。测试在隔离的内存库上运行。

该工程用于本地复现。默认仅监听回环地址。展示用地图只包含位置、障碍物和出口，未引入课程引擎、原地图、精灵图像、玩家存档或生产环境配置。
