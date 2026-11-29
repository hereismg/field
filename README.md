# Field

把二维网格上的 **A 场（向量）/ B 场（标量）** 系统搬进 Minecraft 的 Forge 模组。

> 当前状态：**M1**。吸引方块已经生效：站在它 7×7×7 的立体范围内会被持续拉向方块中心，
> 多个方块的贡献逐格相加（和 demo 一致）。其余五种方块、可视化还没做。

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

## 排障

### 启动就崩，崩溃报告写 `constructed 0 mods: [], but had 1 mods specified: [field]`

`build/sourceSets/main` 里没有编译产物了（这个 MDK 开了 `merge-source-sets`，类会被合并到那里）。
通常是上一次构建被中途打断（Ctrl+C、强杀进程）导致的。修复：

```powershell
.\gradlew clean build
```

`build.gradle` 里已经加了一道检查：`runClient` / `runServer` 启动前如果发现没有 `.class`，
会在 Gradle 阶段直接报错并提示上面这行命令，而不是让 Minecraft 崩掉。

### 其它注意

- 不要同时开两个客户端共用 `run/` 目录；
- 想退出游戏就关游戏窗口，尽量别在终端里 Ctrl+C 打断 Gradle 构建。

## 已验证

- `gradlew build` 通过，产出 `field-0.1.0.jar`
- `gradlew runServer` 启动成功，`TickEvent.PlayerTickEvent.Post` 订阅没有报错：

```
[field] 场系统已加载（M1）：吸引方块会拉扯附近玩家
[field] config loaded: gain=0.015 drag=0.85 radius=3 affectMobs=false
[field] common setup: 方块 1 个已注册
Done (0.315s)! For help, type "help"
```

- 客户端里放方块的效果需要你实际走两步确认（服务端无玩家，测不出手感）。

## 现在能做什么

- 进游戏，在创造模式「建筑方块」里找到 **场核心**（`field:field_core`），放下、破坏都正常。
- **站在方块周围 7×7×7 的立方体内会被持续拉向它**（含垂直方向）。两块吸引方块的场会逐格相加，中间那条线会互相抵消
  （和 Python demo 的行为一致）。
- `/field info` 输出脚下坐标和采样到的 `A` / `B` 值，用来确认场是否生效。
- 按 **O** 打开**场核心参数页**，拖滑条就能调牵引强度、覆盖半径，开关调试读数。
- 创造模式「战斗」标签里有 **场域目镜**（`field:field_goggles`）：**戴在头上**就能在世界里看到场
  —— 范围内每个方块盖一层半透明薄膜 + 细描边，整片区域一圈外框，颜色随 `|A|` 从暗绿走到暖黄，
  并且像呼吸一样轻微脉动（视觉参考 Create 的强力胶）；摘下来立刻消失。
- 屏幕左上角常驻一行调试读数（`A` / `|A|` / `B`），可在配置页里关掉。
- 配置项也会写回 `run/config/field-common.toml`：`gain` / `drag` / `radius` / `affectMobs` / `showDebug`。

## 手感参数

`gain` 是**每 tick 叠加到速度上的量**（格/tick），默认 `0.015`。
地面摩擦大约是每 tick ×0.91，所以稳定速度约等于 `gain × 10 ≈ 0.15 格/tick ≈ 3 格/秒`，
差不多是一个步行的 70%。

觉得太弱就调到 `0.03`，太强（像被吸尘器吸）就降到 `0.008`。改完直接重进世界即可，
不需要重启客户端。

> 注意：如果你之前跑过旧版本，`run/config/field-common.toml` 里可能残留 `gain=3.0`，
> 它会被新范围夹到上限。删掉这个文件让它重新生成即可。

## 配置页（O 键）

| 项 | 范围 | 说明 |
| --- | --- | --- |
| 牵引强度 | 0 – 0.2（步长 0.001） | 每 tick 叠加速度，默认 0.015 |
| 覆盖半径 | 1 – 8（步长 1） | 三维切比雪夫半径，3 = 7×7×7 |
| 描边宽度 | 0.02 – 5 | 场范围盒的线宽（格），默认 0.3 |
| 填充透明度 | 0 – 255 | 范围盒填充，0 = 只画线框，默认 40 |
| 箭头密度 | 0 – 1 | 0 不画箭头，1 每个覆盖格都画，默认 0.15 |
| 调试信息 | 开 / 关 | 左上角 `A` / `|A|` / `B` 读数 |

- 拖动时**立刻生效**（只改内存里的镜像），关闭页面时写盘；
- 页面**不暂停游戏**，可以一边拖一边看场的变化；
- 页面底部实时显示你当前位置的 `A` 和 `B`；
- 「恢复默认」把三项一次重置。

范围：**只在单机（整合服务器）下生效**。专用服务器上客户端改的是自己那份配置，
不会影响服务端 —— 那需要额外的同步包，属于 P3。

## 代码结构

```
src/main/java/com/mg/field/
├─ FieldMod.java            @Mod 入口：注册方块、配置、创造模式标签
├─ core/                    纯 Java 层，不 import Minecraft
│  ├─ FieldSpec.java        record：半径 / 模式 / 符号 / 强度 / 衰减
│  ├─ FieldKind.java        六种方块 A R C L S B 及其默认 spec
│  └─ Vec3f.java            三维向量
├─ world/
│  ├─ FieldSampler.java     采样：遍历附近场方块，按 spec 累加
│  └─ FieldForces.java      服务端每 tick 把 A 叠进玩家速度
├─ registry/
│  ├─ FieldBlock.java       绑定了 FieldKind 的方块
│  ├─ FieldBlocks.java      方块 + BlockItem
│  └─ FieldItems.java       场域目镜（EQUIPPABLE / HEAD）
├─ config/FieldConfig.java  ForgeConfigSpec + setter / save
├─ command/FieldCommands.java /field
└─ client/
   ├─ FieldClient.java      客户端入口
   ├─ ClientFieldForces.java 客户端侧施力（玩家位移由客户端决定）
   ├─ FieldKeybinds.java     O 键 → 打开配置页
   ├─ FieldWorldView.java    戴目镜时画世界内箭头 + 粒子
   └─ gui/
      ├─ FieldConfigScreen.java  参数页（滑条 / 恢复默认 / 实时读数）
      └─ FieldDebugOverlay.java  左上角 A/B 读数
```

## 路线图

| 阶段 | 内容 | 状态 |
| --- | --- | --- |
| M0 | 骨架：能编译、能启动、注册链路通 | ✅ |
| M1 | 吸引方块 + 采样 + 玩家受力 + 配置生效 | ✅ |
| P1 | 配置页（O 键）+ 调试读数 | ✅ |
| P2 | 场域目镜 + 世界内箭头 / 粒子 | ✅ |
| P2.5 | 目镜的头部外观模型（目前戴上头上不可见） | ⬜ |
| M2 | 六种方块（A/R/C/L/S/B）+ 命令 + GameTest | ⬜ |
| M3 | 客户端箭头可视化 | ⬜ |
| M4 | 生物 / 多人 / 性能 | ⬜ |

## 设计要点

- **场是方块布局的纯函数**，所以不存档场值、也不做网络同步：客户端手上就有方块数据。
- **core 包不依赖 Minecraft**，可以脱离游戏跑 JUnit。
- **场是立体的**：覆盖范围 7×7×7，向量指向方块中心，玩家速度会带上垂直分量。
- 施力用 `addDeltaMovement`（外力叠加），不是直接改 `setDeltaMovement`，避免吃掉玩家输入。
