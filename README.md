# SentryAC v1.0.0 — Purpur 1.21.11 反作弊插件

[![License: MIT](https://img.shields.io/badge/License-MIT-green.svg)](LICENSE)
[![Minecraft 1.21.11](https://img.shields.io/badge/Minecraft-1.21.11-blue.svg)]()
[![Purpur](https://img.shields.io/badge/Purpur-1.21.11-purple.svg)]()

完全开源（MIT 协议），已针对 **Purpur 1.21.11**（Paper API 1.21.11，Java 21）编译，并在 Purpur 1.21.11-2568 实际启动 + 协议级外挂模拟测试通过。

## 安装（小白服主看这里）

1. 下载仓库根目录的 `SentryAC-1.0.0.jar`（或到 [Releases](https://github.com/ChenjunMC/SentryAC/releases) 页面下载），直接放入服务端 `plugins/` 文件夹（不需要安装任何前置插件）。
2. 重启服务器，插件会自动生成 `plugins/SentryAC/config.yml`。
3. 可选：在控制台或游戏内执行 `/sac status`、`/sac adapters` 确认检测与适配状态。

> 无硬依赖、无需额外库；不支持 Folia（Purpur 不受影响）。

## 检测模块

| 模块 | 说明 | 默认处罚 |
|---|---|---|
| `fly` | 空中悬停、无跳跃效果持续上升 | 8 VL 处罚 + 回拉 |
| `speed` | 水平移速异常（自动计算速度药水/冰面/灵魂疾行/适配倍率） | 8 VL 处罚 + 回拉 |
| `jesus` | 水面行走 | 10 VL 处罚 + 回拉 |
| `nofall` | 高处落地无摔落伤害（默认仅告警，避免领地免伤误判） | 仅告警 |
| `reach` | 基于 `entity_interaction_range` 属性 + 延迟补偿的攻击距离 | 5 VL 处罚 |
| `killaura` | 多目标切换、背后命中 | 6 VL 处罚 |
| `autoclicker` | 高 CPS 且攻击间隔标准差极低（按真实攻击事件统计，持续挖方块不会误判） | 10 VL 处罚 |
| `fastbreak` | 破坏间隔低于「方块硬度 × 18ms」与下限 45ms 的较大值（自动适配效率/急迫附魔、连锁挖矿、创世神） | 6 VL 处罚并取消破坏 |
| `fastplace` | 高频放置方块 | 8 VL 处罚并取消放置 |
| `scaffold` | 仰头却在脚下搭路 | 6 VL 处罚并取消放置 |
| `commandspam` | 短时间刷命令 | 6 VL 处罚并取消 |

所有检测均带 **VL 衰减（默认 60 秒）**、**告警限流**、**传送/击退/爆炸/重生/进服宽限期**，并支持 `sentryac.bypass` 及单模块 `sentryac.bypass.<check>` 权限。

## 常见插件适配（开箱即用）

插件启动时自动识别以下已安装插件并启用对应适配（均可在 `config.yml` 的 `adaptations` 中逐项开关，`/sac adapters` 可查看实际生效项）：

| 插件 | 适配方式 |
|---|---|
| **AuraSkills** | 技能冲刺/二段跳/传送给额外速度豁免；速度阈值 ×1.3；滞空判定 +6 tick |
| **GSit** | 坐下（载具）或非水中躺下姿态时跳过移动检测 |
| **veinminer-paper** | 同 tick 连锁破坏视为合法，并给方块检测 800ms 宽限 |
| **worldedit-bukkit** | 存在 WorldEdit 编辑会话（或 `worldedit.*` 权限）时跳过挖掘/放置检测 |
| **Dominion** | 传送/速度变化额外宽限，领地传送不误判 |
| **OrbitalStrikeCannon / orbitalstrike** | 爆炸/击飞给 4 秒移动豁免，避免被炸飞误判 Fly |
| **WeaponMaker** | 近战距离阈值 +1.5 格 |
| **ViaVersion / ViaBackwards** | 识别非原生协议客户端：移动阈值 ×1.3、攻击距离 +0.5、关闭视角相关检测（两个适配键可分别在 GUI 关闭） |
| **AuthMe** | 未登录玩家不参与任何检测 |
| **ControlPlayer** | 被控制玩家（`controlplayer.controlled` 权限/元数据）免检，也可用 `/sac exempt <玩家> <秒>` 手动豁免 |
| **Multiverse-Core** | 跨世界传送宽限并重置检测状态 |
| **SimpleRTP** | 随机传送后的传送宽限覆盖 |
| **QuickShop-Hikari** | 商店交互不触发攻击/方块异常 |
| **Shopkeepers(Addon)** | 带 NPC 元数据的实体不参与攻击距离判定 |
| **ProtocolLib** | 识别并兼容共存（不依赖） |
| **RapidBan** | 可选：`violation.use-rapidban: true` 时处罚改走 `rapidban-command` |
| **LuckPerms / Vault / PlaceholderAPI / XConomy / CoreProtect / 聊天、菜单、箱子、皮肤、语音、MOTD 等其余插件** | 走标准 Bukkit 接口，无冲突；不产生误判（菜单类只影响界面，不涉及移动/战斗判定） |

## 命令与权限

| 命令 | 说明 |
|---|---|
| `/sac reload` | 重载配置与适配 |
| `/sac status` | 查看模块、适配、违规/处罚统计 |
| `/sac adapters` | 查看每个插件的适配是否生效 |
| `/sac alerts` | 开关自己的告警接收 |
| `/sac verbose` | 开关详细调试输出 |
| `/sac exempt <玩家> <秒\|off>` | 临时豁免某玩家（如活动/特殊玩法） |
| `/sac clearvl <玩家>` | 清空某玩家 VL |
| `/sac logs` | 查看最近违规记录 |
| `/sac gui` | 打开图形化配置界面（可点击开关、调参） |
| `/sac set <配置路径> <值>` | 命令行直接修改任意配置项，如 `/sac set checks.speed.max-bps 8.5` |
| `/sac punish add\|remove\|list` | 管理处罚命令列表 |

- `sentryac.command`：使用管理命令（默认 OP）
- `sentryac.alerts`：接收告警（默认 OP）
- `sentryac.bypass`：完全绕过检测（默认 OP）
- `sentryac.bypass.<check>`：绕过单个模块（默认 false）
- `sentryac.exempt`：使用 `/sac exempt`（默认 OP）

## 图形化配置界面（`/sac gui`）

全部配置都可以在游戏内用箱子界面完成，无需手动改文件：

- **主菜单**：检测模块 / 插件适配 / 豁免与宽限 / 违规与处罚 / 世界名单 / 运行状态 / 重载
- **检测模块**：左键进入详细调节，右键快速开关；详细页内  
  `左键 +1 步`、`右键 -1 步`、`Shift+左键 +10 倍`、`Shift+右键 -10 倍`，布尔项左键切换
- **插件适配**：逐项开关 15 个适配项（含 ViaBackwards），显示已安装/生效状态
- **豁免与宽限**：进服、传送、世界、传送门、重生、击退、受伤、爆炸宽限，按 100/250ms 步进
- **违规与处罚**：VL 衰减、处罚冷却、RapidBan、告警控制台/日志、告警间隔；处罚命令用 `/sac punish add/remove/list` 编辑
- **世界名单**：点击切换世界是否完全禁用检测
- 每次点击修改都会立即写入 `config.yml` 并热生效，不重置在线玩家数据

## 调参建议

- 默认处罚是踢出：`violation.punish-commands`，可改成 `tempban` 等命令，支持 `{player}` `{check}` `{vl}`。使用 RapidBan 时把 `use-rapidban` 设为 `true` 并核对 `rapidban-command`。
- 若服务器延迟较高或玩家反馈卡顿误判，优先放宽 `checks.speed.max-bps`（默认 7.2）与 `checks.reach.extra-reach`（默认 0.85）。
- `checks.nofall.alert-only` 建议保持 `true`，因为 Dominion 等领地插件可能取消摔落伤害。
- 纯生存已做误判防护：粘液块/床弹跳不计入 Fly，服务器卡顿成批到达的移动包不计入 Speed，AutoClicker 只统计攻击事件不统计挖方块挥臂，回拉前会检查落点是否被方块占据。
- 新装插件后执行 `/sac adapters`，若显示“未安装”说明插件名不匹配，可在 `adaptations` 中确认。
- 告警日志位于 `plugins/SentryAC/logs/alerts.log`。
- 遇到配置项在 `config.yml` 中的路径，可直接用 `/sac set <路径> <值>` 修改，例如 `/sac set checks.killaura.target-window-ms 800`。


## 仓库文件说明

| 路径 | 说明 |
|---|---|
| `SentryAC-1.0.0.jar` | 已编译好的插件，直接放进 `plugins/` 即可使用 |
| `config.yml` | 默认配置文件参考（首次启动会自动生成到 `plugins/SentryAC/`） |
| `src/main/java/com/sentryac/` | 插件源码 |
| `src/main/resources/` | `plugin.yml` 与默认 `config.yml` |
| `pom.xml` | Maven 构建配置（Paper API 1.21.11，Java 21） |
| `LICENSE` | MIT 开源协议 |

## 从源码构建

需要 JDK 21 与 Maven：

```bash
mvn -DskipTests package
# 产物位于 target/SentryAC-1.0.0.jar
```

## 图形界面操作速查

`/sac gui` 打开后：

- 检测模块页：**左键**进入调参，**右键**快速开关
- 调参页：**左键 +1 步**、**右键 -1 步**、**Shift+左键 +10 倍**、**Shift+右键 -10 倍**
- 所有修改立即写入 `plugins/SentryAC/config.yml` 并热生效
