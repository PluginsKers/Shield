<p align="center">
  <img src="assets/brand.svg" alt="Shield" width="294" height="80">
</p>

<p align="center">
  <strong>基于玩家行为分析的反作弊，适用于 Paper、Folia、Canvas 与 Purpur</strong>
</p>

<p align="center">
  <a href="https://github.com/PluginsKers/Shield/releases">下载</a>&nbsp;&nbsp;
  <a href="#开始使用">安装</a>&nbsp;&nbsp;
  <a href="https://shield.i5res.com">官网</a>&nbsp;&nbsp;
  <a href="https://github.com/PluginsKers/Shield/issues">问题反馈</a>
</p>

<p align="center">
  <a href="README.md">English</a>&nbsp;&nbsp;简体中文
</p>

Shield 记录玩家的移动、战斗与交互，与原版客户端能做到的动作逐条比对。不符合的动作达到一定数量后，这名玩家进入[后台](https://shield.i5res.com/dashboard)的复查队列。服主在后台回放每一处，再决定是否封禁。

本仓库是安装在游戏服务器上的插件，负责采集并上报事件，执行已开启的警告与踢出。插件不封禁玩家。检测由 Shield 服务完成，游戏服务器须能连接该服务。

## 开始使用

1. 在[官网](https://shield.i5res.com/register)注册账户。Shield 管理员开通订阅后，在[后台](https://shield.i5res.com/dashboard#servers)接入服务器并复制密钥。
2. 按[兼容范围](#兼容范围)安装与 Minecraft 版本对应的 ProtocolLib。
3. 从[发行版](https://github.com/PluginsKers/Shield/releases)下载 `shield-<version>-mc<minecraft-version>.jar`，放入 `plugins` 目录。没有对应版本的包时，使用 `shield-<version>.jar`。同一发行版中的 JAR 都是同一个插件，只安装一个。
4. 新建 `plugins/shield/config.yml`，填入密钥:

   ```yaml
   server-key: "粘贴密钥"
   ```

5. 重启服务器，执行 `/shield`。“已发送”的批数开始增加，即为接入成功。

升级时替换 JAR 并重启服务器。保留 `plugins/shield` 目录，里面有配置、待上报的事件和已执行的警告与踢出记录。

## 兼容范围

支持 Minecraft 1.21.7 及以上版本。Shield 0.1.35 的实测组合:

| Minecraft | Java | ProtocolLib (Jenkins 构建) | 实测的服务端构建 |
| --- | --- | --- | --- |
| 26.4.1 | 25 | `ProtocolLib.jar` ([781][pl781]) | Canvas 1068 (Alpha 版) |
| 26.4 | 25 | `ProtocolLib.jar` ([781][pl781]) | — |
| 26.3 | 25 | `ProtocolLib.jar` ([781][pl781]) | Paper 190、Folia 6、Canvas 1001、Purpur 2651 |
| 26.2 | 25 | `ProtocolLib.jar` ([781][pl781]) | Folia 7、Canvas 994 |
| 26.1.2 | 25 | `ProtocolLib-Spigot.jar` ([769][pl769]) | Folia 8、Canvas 876 |
| 26.1、26.1.1 | 25 | `ProtocolLib-Spigot.jar` ([769][pl769]) | — |
| 1.21.11 | 21 | `ProtocolLib-Spigot.jar` ([769][pl769]) | Folia 14、Canvas 794 |
| 1.21.9、1.21.10 | 21 | `ProtocolLib-Spigot.jar` ([769][pl769]) | — |
| 1.21.8 | 21 | `ProtocolLib-Spigot.jar` ([769][pl769]) | Folia 6 |
| 1.21.7 | 21 | `ProtocolLib-Spigot.jar` ([769][pl769]) | Paper 32 |

`ProtocolLib.jar` 要求 Minecraft 26.2 或更高版本。更早的版本使用 `ProtocolLib-Spigot.jar`，Folia 与 Canvas 也是如此。

Shield 依赖 Paper API，不能在 Spigot、Fabric 与 Forge 上运行。使用 Velocity 或 BungeeCord 时，装在后端服务器上。

## 配置

只有 `server-key` 必须填写。

| 配置项 | 默认值 | 说明 |
| --- | --- | --- |
| `server-key` | 无 | 从后台复制的密钥 |
| `endpoint` | `https://api.i5res.com/shield/v1/events` | 事件的上报地址 |
| `enabled` | `true` | Shield 总开关 |
| `interventions.enabled` | `true` | 警告与踢出的总开关 |
| `interventions.warning.enabled` | `true` | 在聊天栏向玩家发送红字警告 |
| `interventions.warning.windows` | `3` | 连续多少个窗口出现异常后警告，取值 1–100 |
| `interventions.warning.message` | `行为异常` | 警告文字，1–256 个字符，单行 |
| `interventions.kick.enabled` | `false` | 踢出玩家 |
| `interventions.kick.windows` | `3` | 连续多少个窗口证据充分后踢出，取值 1–100 |
| `interventions.kick.message` | `异常行为持续发生` | 踢出文字，1–256 个字符，单行 |

每个窗口长 8 秒。

修改 [`config.yml`](src/main/resources/config.yml) 后执行 `/shield reload`。修改 `server-key` 或 `endpoint` 后须重启服务器，重启前无法用命令更改设置。

配置含有未知项、类型错误或超出范围的值时，插件不会启动。重载时遇到这样的文件，插件继续使用原来的配置。

## 命令

| 命令 | 用途 |
| --- | --- |
| `/shield` | 查看运行状态、已发送与待发送的数量 |
| `/shield enable`<br>`/shield disable` | 开启或关闭 Shield。关闭期间停止采集与处置，待上报的事件留在本地 |
| `/shield interventions enable`<br>`/shield interventions disable` | 允许或停止警告与踢出，采集照常进行 |
| `/shield reload` | 应用对 `config.yml` 的修改 |

命令可在控制台执行。玩家需要 `shield.admin` 权限，OP 默认拥有。开启与关闭命令会把设置写入 `config.yml`。

## 数据

插件上报以下内容:

- 玩家的 UUID、名称、客户端版本、所在世界、游戏模式与位置
- 移动、战斗、方块与物品栏操作，以及当时的延迟、药水效果与移动属性
- 服务端版本、TPS、每刻耗时与采集状态
- 警告与踢出的结果

插件不采集聊天内容与玩家 IP。事件字段见 [`PacketSample`](src/main/kotlin/com/eyreland/shield/capture/PacketSample.kt)。

无法连接服务时，事件存入 `plugins/shield/inference-spool`，恢复后补传。队列最多保留 6 小时、256 MiB 或 4096 批，超出后先删最早的。待发送与丢弃的数量可用 `/shield` 查看。

上报后的事件保存多久、作何用途，见[官网的常见问题](https://shield.i5res.com/#faq)。

## 从源码构建

构建需要 JDK 25。

```bash
./gradlew build
```

Windows 使用 `.\gradlew.bat build`。产物在 `build/distributions`，包括通用包 `shield-<version>.jar`，以及 [`build.gradle.kts`](build.gradle.kts) 所列各个 Minecraft 版本的命名副本。用 `-Pversion=<version>` 指定插件版本。

[GitHub Actions](https://github.com/PluginsKers/Shield/actions/workflows/build.yml) 会构建每个 PR，JAR 附在运行记录里。

## 参与贡献

反馈问题时，请附上服务端名称与构建号，Minecraft、Java、ProtocolLib 与 Shield 的版本，复现步骤和相关日志。发布日志前先删去密钥与玩家信息。

欢迎提交修复与兼容性改进。工单和 PR 推荐使用英文，也接受其他语言。每个 PR 只解决一个问题，提交和 PR 标题以 `fix:`、`feat:` 或 `docs:` 等 Conventional Commits 前缀开头。

## 许可证

Copyright (C) 2026 PluginsKers.

Shield 使用 [AGPL-3.0-only](LICENSE) 许可证，并附加与 Minecraft 服务端、ProtocolLib 链接的许可。[NOTICE](NOTICE) 载有该附加许可与 JAR 内第三方组件的声明。

[pl769]: https://ci.dmulloy2.net/job/ProtocolLib/769/
[pl781]: https://ci.dmulloy2.net/job/ProtocolLib/781/
