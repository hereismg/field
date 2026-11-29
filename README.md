# Field

把二维网格上的 **A 场（向量）/ B 场（标量）** 系统搬进 Minecraft 的 Forge 模组。

> 当前状态：**M0 骨架**。只有一个不含任何行为的占位方块 `field:field_core` 和一条
> 恒返回 0 的 `/field info`。场的计算、六种方块、可视化都还没实现。

## 环境要求

| 项 | 版本 |
| --- | --- |
| Minecraft | 26.3 |
| Forge | 26.3-66.1.9 |
| JDK | **25**（Gradle 与编译都用它） |
| Gradle | 9.7.1（由 wrapper 自动下载） |

`JAVA_HOME` 必须指向 JDK 25。本机是 `C:\Program_Files\Java\25.0.3`。

## 跑起来

```powershell
$env:JAVA_HOME = "C:\Program_Files\Java\25.0.3"
.\gradlew runClient
```

首次运行会下载 Gradle、Forge 和 Minecraft 资源，比较久。编译打包用 `.\gradlew build`，
产物在 `build/libs/field-0.1.0.jar`。

### 本机构建的两个网络补丁（只影响这台机器）

`maven.minecraftforge.net` 在本地直连经常超时（实测 1.5–70 KB/s，还常直接断），所以做了两件事：

| 文件 | 作用 |
| --- | --- |
| `C:\Users\Mg\.gradle\gradle.properties` | 给 Gradle 配代理 `127.0.0.1:7897`（VPN 的系统代理端口） |
| `C:\Users\Mg\.gradle\init.gradle` | 让 `net.minecraftforge:*` 和 `de.oceanlabs.mcp:*` 走 USTC 的 BMCLAPI 镜像 |

这两个文件都不在项目里，换机器/换网络时删掉即可。代理端口变了要同步改 `gradle.properties`。

## 已验证

- `gradlew build` 通过，产出 `field-0.1.0.jar`
- `gradlew runServer` 启动成功，日志里能看到：

```
[field] 骨架已加载（M0）：场计算尚未实现
[field] config loaded: gain=3.0 drag=0.85 radius=3 affectMobs=false
[field] common setup: 方块 1 个已注册
Done (1.664s)! For help, type "help"
```

客户端里放方块的效果还没在真机上看过（M0 只需要能加载，模型/贴图按 1.21.4+ 的
`assets/field/items/*.json` 格式写的，未做视觉验收）。

## 现在能做什么

- 进游戏，在创造模式「建筑方块」里能找到 **场核心**（`field:field_core`），放下、破坏都正常。
- `/field info` 输出脚下坐标和 A / B 值（目前恒为 0）。
- 配置项已经生效：`config/field-common.toml` 里有 `gain` / `drag` / `radius` / `affectMobs`。

## 代码结构

```
src/main/java/com/mg/field/
├─ FieldMod.java            @Mod 入口：注册方块、配置、创造模式标签
├─ core/                    纯 Java 层，不 import Minecraft
│  ├─ FieldSpec.java        record：半径 / 模式 / 符号 / 强度 / 衰减
│  ├─ FieldKind.java        六种方块 A R C L S B 及其默认 spec
│  └─ Vec2.java             水平二维向量
├─ world/
│  └─ FieldSampler.java     采样入口（M0 恒为 0，M1 填实现）
├─ registry/
│  └─ FieldBlocks.java      方块与物品注册
├─ config/
│  └─ FieldConfig.java      ForgeConfigSpec
├─ command/
│  └─ FieldCommands.java    /field
└─ client/
   └─ FieldClient.java      客户端入口（可视化在 M3）
```

## 路线图

| 阶段 | 内容 | 状态 |
| --- | --- | --- |
| M0 | 骨架：能编译、能启动、注册链路通 | ✅ |
| M1 | A 方块 + 采样 + 玩家受力 + 配置生效 | ⬜ |
| M2 | 六种方块（A/R/C/L/S/B）+ 命令 + GameTest | ⬜ |
| M3 | 客户端箭头可视化 | ⬜ |
| M4 | 生物 / 多人 / 性能 | ⬜ |

## 设计要点

- **场是方块布局的纯函数**，所以不存档场值、也不做网络同步：客户端手上就有方块数据。
- **core 包不依赖 Minecraft**，可以脱离游戏跑 JUnit。
- **场只作用于水平移动（X/Z）**，Y 方向留给重力和跳跃；覆盖范围是同一水平面 7×7。
- 施力用 `addDeltaMovement`（外力叠加），不是直接改 `setDeltaMovement`，避免吃掉玩家输入。
