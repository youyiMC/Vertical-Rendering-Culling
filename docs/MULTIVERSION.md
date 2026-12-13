# 跨小版本发行：可行性与方案

问题：能不能让一个模组覆盖整个 NeoForge 1.21.x（以及 Fabric 1.21.x），从而把 git 分支压到
「每 loader 一条」，也避免一次 release 里塞很多构建？

## 先说结论

- **「一个 jar 通吃整个 1.21.x」不现实**，不建议做。
- **「一份源码 + 矩阵构建，每小版本一个产物」完全现实**，也是当前主流做法。
- **「同代内几个小版本共用一个 jar」可以做到**，但要按「目标 API 描述符是否一致」逐版本核对，
  不是无脑合并。

## 版本耦合的真实分布（本仓库实测）

68 个 `.java` 里：

| 类别 | 数量 | 说明 |
| --- | --- | --- |
| 纯逻辑（零 MC / 加载器 / Sodium 依赖） | **51** | `culling/`、`preload/`、`strategy/`、`trigger/`、大部分 `config/` |
| 触 MC 或加载器 API | 14 | 入口、事件、三个 GUI 屏、`Config`、`DhLodTakeover`、`SodiumPreloadSupport`、两套 mixin |
| 触 Sodium / fastutil / joml | 9 | 与上一行有重叠 |

结论：**版本耦合集中在 23 个文件、约 1/3**，而且真正对 MC 内部实现敏感的只有 14 个里的少数
调用点（`ClientLevel#getMinSection/getMaxSection`、`LevelChunk#getSection`、
`SectionPos#blockToSectionCoord`、`RenderFrameEvent.Pre`、`CustomizeGuiOverlayEvent.DebugText`、
`ModConfigSpec`）。这是本模组可移植性最好的资产。

## 为什么「一个 jar 通吃」不行

1. **Mixin 是二进制绑定**。`@Inject(method = "update", ...)` 在编译期就固定了目标方法名与
   描述符；任何一个目标小版本改了签名，attach 就失败——本仓库在 Sodium 0.6→0.8 上已经踩过一次
   （`ChunkUpdateType` 的 attach error 直接把世界加载带崩），最后靠两套 typed adapter +
   `VrcMixinPlugin` 按运行时探测选择解决。办法有效，但成本随变体数线性增长。
2. **加载器元数据只是声明**。`neoforge.mods.toml` 里 `minecraft` 的 `versionRange` 写
   `[1.21.1,1.22)` 语法上合法，但加载器不会因此保证字节码在 1.21.4 上能跑。
3. **NeoForge 的小版本号与 MC 小版本绑定**：1.21.1 → 21.1.x、1.21.2 → 21.2.x、1.21.3 → 21.3.x、
   1.21.4 → 21.4.x、1.21.5 → 21.5.x（见 [NeoForge 版本表](https://ftb.fandom.com/wiki/NeoForge)）。
   每跨一档都有 API 与内部类变化，1.21.2 之后渲染相关改动尤其多。
4. **社区共识**：模组依赖真实类，游戏每次更新类就变，所以「一个 mod 跑多个版本」基本不成立
   （见 [SpigotMC 讨论](https://www.spigotmc.org/threads/using-one-version-of-a-mod-on-multiple-versions-of-the-game.659901/)）。

## 为什么「同代内多变体」在本仓库可行

我们已经有一个现成的多变体机制（Sodium 分代选择），而要复用它需要满足一个条件：**目标注入点
在各小版本间描述符一致**。实测：

- `OcclusionCuller#isWithinRenderDistance(CameraTransform, RenderSection, float)`：
  Sodium 0.6.13 与 0.8.15 **一致**；
- `RenderSectionManager#update(Camera, Viewport, boolean)` 与 `updateChunks(boolean)`：
  0.6.13 与 0.8.15 **一致**。

也就是说，本模组的版本耦合主要落在 **Sodium** 而不是 vanilla；Sodium 的 API 面跨 MC 小版本
比 vanilla 稳定得多。这是「1.21.1 + 1.21.4 共用一个 jar」在技术上成立的原因。

## 方案对比

| 方案 | 分支数 | 每 release 构建数 | 工作量 | 风险 |
| --- | --- | --- | --- | --- |
| **A. 单分支 + 矩阵构建**（推荐） | 每 loader 1 条 | 每小版本 1 个 | 中（抽 `core/` + 版本子工程） | 低 |
| **B. 单 jar 多小版本**（运行时变体） | 每 loader 1 条 | 1 个 | 高（每变体编译 + 逐个核对描述符） | 中高：某一版本 attach 失败会整档崩 |
| **C. 现状：单分支单版本** | 每 loader × 每小版本 | 1 个 | 最低 | 低，但分支与构建数随版本线性增长 |

### A 的具体形态

```text
neoforge-1.21.x/            ← 一条分支
├── core/                   ← 51 个纯逻辑文件，禁止 import net.minecraft（构建期强制检查）
├── platforms/neoforge/     ← 14 + 9 个版本相关文件（入口、事件、GUI、mixin、Sodium 适配）
└── versions/1.21.1, 1.21.4, …   ← 只放 gradle.properties 与资源，依赖 core + platform
```

`versions/` 每个目录产出自己的 jar。样板可用 [Stonecutter](https://codeberg.org/stonecutter/docs)
（同一份源码按版本预处理）或直接多 project；`1.21.x` 之外的相邻带可以合成一个 jar。

### B 的具体形态

在 A 的基础上，把 `platforms/neoforge` 里的 adapter 按「代」拆成多个 source set，用
`VrcMixinPlugin` 已有的探测逻辑扩成「MC 版本带 + Sodium 分代」二维判定，一个 jar 装多套。
现成基础设施：[Klotzi111/FabricMultiVersionHelper](https://github.com/Klotzi111/FabricMultiVersionHelper)
（按 mod/版本条件加载 mixin）、[Crossfabric](https://github.com/xnasuni/Crossfabric/wiki/Mixins)
（`@VersionedMixin`）、[Graft](https://github.com/PlayerAnimationLibrary/cloche-graft)
（多 loader/多版本 Gradle 插件 + universal jar 合并）。

## 建议

1. **短期**：走 A。分支按 `loader` 划（`neoforge-1.21.x`、`fabric-1.21.x`），小版本用
   `versions/` 子工程 + tag，不用分支。这样「分支数 = loader 数」，正是你想要的精简。
2. **release 构建数**：A 下每个小版本一个 jar，但可以只对「你实际在跑、且社区有需求」的版本发布，
   其余不构建（矩阵是按需跑，不是每次全跑）。
3. **想进一步压成 1 个构建**，再考虑 B，并且**只合并描述符已核对一致的相邻小版本**；先在 1.21.1 +
   1.21.4 上试点，成功再扩。
4. **Fabric 移植天然适配 A**：`core/` 与 `platforms/fabric` 两层即可，`culling/`、`preload/`、
   `strategy/` 一行不改。

## 对当前仓库的落地改动

1. 把 51 个纯逻辑文件挪进 `core/`（source set 或子工程），加一条构建期检查：
   出现 `import net.minecraft.` 就 fail。
2. `platforms/neoforge` 保留 23 个版本相关文件。
3. 加 `versions/<mc>/gradle.properties` 与矩阵任务，从 `-Pmc_version` 生成产物。
4. `VrcMixinPlugin` 的判定从「Sodium 分代」扩成「MC 带 × Sodium 分代」，为将来的 B 方案留口。

## NeoForge 1.21.x 的分支带划分（2026-12-12 评估）

决定能否合并的只有四个变量，按风险从高到低：

| 变量 | 我们的暴露面 | 风险 |
| --- | --- | --- |
| vanilla 方法签名 | `getMinSection/getMaxSection`、`LevelChunk#getSection`、`SectionPos`、`Camera#getPosition` | **中**：1.21.2 改过名且语义变了 |
| NeoForge 事件 | `RenderFrameEvent.Pre`、`CustomizeGuiOverlayEvent.DebugText`、`ModConfigSpec` | 低 |
| Sodium 内部 | `isWithinRenderDistance`、`update`、`updateChunks`、任务队列词汇 | 低：已实测 0.6.13 与 0.8.15 描述符一致 |
| GUI 渲染 | 三个屏只用 `GuiGraphics` 的高层方法（`drawString` / `drawCenteredString` / `fill`）与 `Button.builder` | 低 |

**唯一硬断裂点是 MC 1.21.2**：[NeoForge 1.21.2 primer](https://raw.githubusercontent.com/neoforged/.github/refs/heads/main/primers/1.21.2/index.md) 明确写了
`getMinBuildHeight→getMinY`、`getMaxBuildHeight→getMaxY`、`getMinSection→getMinSectionY`、
`getMaxSection→getMaxSectionY`，且后两者**数值比旧版小 1**。改名是机械的，off-by-one 才是埋雷处
（`SodiumPreloadSupport.state()` 与两个 mixin 的边界判断都吃这个值）。

1.21.6 的渲染管线重做（`RenderPipeline` / `GuiRenderState` / `GuiRenderer#prepare`）对我们的影响
被低估了：三个 GUI 屏没有任何 `RenderPipeline`、`BufferBuilder`、`RenderType` 直接调用，
`GuiGraphics` 的高层方法在 1.21.6+ 里依然存在（只是内部改成写 render state），所以预计**不用改代码**，
但仍需一次编译确认。

### 建议：3 条分支带

| 分支 | MC | NeoForge 构建基准 | 理由 |
| --- | --- | --- | --- |
| `neoforge-1.21.1` | 1.21 – 1.21.1 | 21.1.268 | 已实机验证；社区主力档 |
| `neoforge-1.21.2-5` | 1.21.2 – 1.21.5 | 21.5.x（矩阵另出 21.4） | 只差 `getMinSectionY` 那组改动；Sodium 0.6/0.8 各自都有 1.21.4/1.21.5 构建 |
| `neoforge-1.21.6-11` | 1.21.6 – 1.21.11 | 21.8.x 或 21.11.x | 渲染管线重做期；1.21.7 无稳定 NF（21.6/21.7 beta-only） |

`neoforge.mods.toml` 对应写法：`minecraft versionRange="[1.21.2,1.21.6)"`、`neoforge versionRange="[21.2,)"`。

### 每条带的验收清单（决定要不要拆）

1. `./gradlew compileJava` 对着该带的 NeoForge 基准通过；
2. `javap` 核对两条 Sodium 注入点描述符（脚本化，失败即拆）；
3. `test` 102 个单测全绿（纯逻辑，理论上与版本无关）；
4. 进游戏：F3 计数非零、GUI 三屏可开、DH 接管 on/off 出现；
5. 编译失败或混不动 → 降级拆成 `1.21.2-4` / `1.21.5` / `1.21.6-8` / `1.21.9-11` 四条。

**约束**：本机 Maven 仓库不可达（`maven.neoforged.net` / Maven Central），验证需要能联网的环境或代理。
## 12-13 实测修正（真机构建验证）

### 三条带 → 四条带：Sodium 分代不跟小版本走

按 Modrinth 的 Sodium 构建清单实测（每 MC 小版本可用的 Sodium 版本）：

| MC | 可用 Sodium | 队列词汇 | 设置界面 |
| --- | --- | --- | --- |
| 1.21.1 | 0.6.x **和** 0.8.x | 两套都有 | 两套都有 |
| 1.21.2 | 0.6.0-beta 系列 | `ChunkUpdateType` | `SodiumGameOptionPages` |
| 1.21.3 / 1.21.4 / 1.21.5 | 0.6.x | `ChunkUpdateType` | `SodiumGameOptionPages` |
| 1.21.6 / 1.21.7 / 1.21.8 | 0.6.13 **和** 0.7.x | **`TaskQueueType`（0.7 已换）** | `SodiumGameOptionPages`（仍是旧界面） |
| 1.21.9 | **没有任何 Sodium 构建** | — | — |
| 1.21.10 | 0.7.2 / 0.7.3 | `TaskQueueType` | 旧界面 |
| 1.21.11 | 0.8.x | `TaskQueueType` | `ConfigEntryPoint` |

两个结论：

1. **1.21.11 必须单独一条带**。0.7 与 0.8 的分界不是队列词汇（两者都是 `TaskQueueType`），而是
   **设置界面**：0.7 仍是 `SodiumGameOptionPages`，0.8 换成 `ConfigEntryPoint`。两套 mixin 的目标类
   在对方 jar 里不存在，无法在一个编译单元里共存（和 0.6/0.8 那次同样的问题）。
2. **1.21.9 实质不可用**：Sodium 没有该版本构建，而本模组是 Sodium 附属，装了也不生效。

修订后的带：`1.21.1` / `1.21.2-1.21.5` / `1.21.6-1.21.10` / `1.21.11`。

### 顺带发现一个真实缺陷

`SodiumCompat.useModernChunkAdapter` 现在要求 `Flavor.MODERN_08`（即存在 `ConfigEntryPoint`）
才装 `TaskQueueType` 那套队列适配器。但 **0.7 是「旧界面 + 新队列」的混合体**，会被判成
`LEGACY_06_07` → 现代队列适配器不装、旧队列适配器又不适用 → **1.21.6–1.21.10 上预载静默失效**。
正确做法是队列适配器只按**类存在性**（`TaskQueueType` / `ChunkUpdateType`）判定，界面适配器才按分代判定。

### `update` 注入点：1.21.5 起多了参数

`javap` 实测：

```text
0.6.13+mc1.21.1 : update(Camera, Viewport, boolean)
0.6.13+mc1.21.5 : update(Camera, Viewport, net.minecraft.client.renderer.FogParameters, boolean)
0.7.3 +mc1.21.8 : update(Camera, Viewport, com.caffeinemc...util.FogParameters, boolean)
0.8.15+mc1.21.11: update(Camera, Viewport, com.caffeinemc...util.FogParameters, boolean)
```

所以捕获实参的 `@Inject` 处理器在 1.21.5+ 一律绑不上。改成**只捕获 `CallbackInfo`**（Mixin 允许
只取参数前缀）即可跨全部版本。

### `getMinSection` 改名（1.21.2 起）

`getMinSection → getMinSectionY`、`getMaxSection → getMaxSectionY`，且**最大值变成闭区间端点**
（比旧版小 1）。三处调用点：`SodiumPreloadSupport.state()`、`SodiumPreloadSupport.runPass()` 的
`PreloadRequest` 参数、Sodium 队列适配器的边界检查。

### 本机构建配方（代理环境，可复用）

1. 代理是 TUN + fake-IP：DNS 返回 `198.18.x.x`，**没有本地 HTTP 端口**，不要配 `systemProp.https.proxyHost`。
2. `Gradle` 必须跑在 **JDK 21 或 25** 上；JDK 17 握手直接 EOF。在修好的带里写
   `org.gradle.java.home=C:/Program Files/Java/jdk-21.0.12`。
3. Gradle 的大文件下载会被代理切断（`Remote host terminated the handshake`）。对策：
   `--max-workers=1` + 用 `-I` 传一个 init 脚本，把「本地镜像仓库」加在 MDG 仓库之前；缺的大文件用
   分块 Range 下载补齐（本次是 `jst-cli-bundle-2.0.11.jar`，57 MB）。
4. **关掉 ECJ**：`-PneoForge.neoFormRuntime.useEclipseCompiler=false`。1.21.5 用 ECJ 重编译会在
   `MobSpawnSettings.java` 报 `Pb(70) type cannot be resolved`，javac 正常。
5. 全量首次构建约 20 分钟（含 Minecraft jar 与反编译），之后命中缓存约 1–2 分钟。