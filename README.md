# Monkepo · 连续移动与云存档

在联网游戏里，如果每走一格都要等服务器应答，玩家会感觉按键迟钝。这个 Spring Boot 示例可以在本地模拟响应延迟，观察小狐狸如何先移动、再由服务器确认整段路径。

![勾选延迟模拟后，狐狸从左下角走到第三行第三列，共 4 步、2 次移动请求，存档已更新到 v3](docs/preview.png)

**Java 25 · Spring Boot · MyBatis · H2 / MySQL · Canvas**

这是从 Monkepo 网页版提取并改编的存档示例。保留账号、会话和持久化流程，使用独立的 7 × 5 地图、像素画和精简的移动规则。完整游戏的战斗、课程代码、原始素材、线上账号和存档均未包含在内。

## 本地运行

请使用 JDK 25。仓库附带 Gradle Wrapper，首次运行需要联网下载 Gradle 和项目依赖。应用默认只监听本机，H2 会在项目的 `data/` 目录保存数据。

| 终端 | 启动 | 运行集成测试 |
| --- | --- | --- |
| Windows PowerShell | `.\gradlew.bat run` | `.\gradlew.bat test` |
| macOS / Linux | `./gradlew run` | `./gradlew test` |

浏览器打开 `http://127.0.0.1:18086/`，注册一个测试账号。登录信息只用于这个示例，请使用单独的测试密码。按 Ctrl+C 停止服务。

## 复现一次连续移动

1. 从左下角起点 `(0, 4)` 出发，勾选「模拟 600 ms 回包延迟」。
2. 快速按下 **↑ ↑ → →**。角色立即显示在 `(2, 2)`。如果后三次按键发生在首次确认之前，页面最终显示 **4 步、2 次移动请求、存档 v3**。
3. 等到「已保存」后刷新页面。坐标、总步数和存档版本保留，本次请求数从零开始。也可以换一个浏览器登录同一账号，旧会话会在下次请求时失效。
4. 继续按 **→ ↑ ↑ → → →** 即可到达旗帜。点击「重新出发」会清零步数，存档版本继续递增。

延迟开关会让浏览器在收到每次移动响应后多等 600 ms 再确认。按键间隔越长，合并机会越少。上面的数字只描述这条操作序列，不能据此推算线上延迟降幅。

## 代码导读

| 关注点 | 主要实现 |
| --- | --- |
| 连续输入 | [app.js](src/main/resources/static/app.js) 中的 `move` 更新本地预览，`flush` 一次只提交一批请求，每批最多 8 步 |
| 存档一致性 | [Adventure.java](src/main/java/game/monkepo/Adventure.java) 在事务内验证会话和整条路径。撞树、越界或越过终点都会使整批失败 |
| 并发写入 | [SaveMapper.java](src/main/java/game/monkepo/SaveMapper.java) 按玩家和版本号执行条件更新，过期请求无法覆盖新进度 |
| 会话 | [Auth.java](src/main/java/game/monkepo/Auth.java) 使用 BCrypt 校验密码，数据库保存随机会话令牌的摘要与过期时间 |
| 自动验证 | [ServerTest.java](src/test/java/game/monkepo/ServerTest.java) 使用 MockMvc 和独立的内存数据库，覆盖并发写入、会话失效、账号隔离、路径校验与通关重置 |

[查看接口、时序和异常恢复](docs/design.md) · [查看数据库表结构](src/main/resources/schema.sql)

默认配置用于本地演示。如需验证 MySQL，请使用独立的测试库，按设计文档配置环境变量。
