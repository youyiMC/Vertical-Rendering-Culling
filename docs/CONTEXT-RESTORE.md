# 上下文恢复记录（2026-12-12）

来源：`上下文2026-12-03.md`（工作区根目录，19,228 行会话流水）+ 磁盘实际状态核对。
原则：只写能对上证据的结论；流水里的话与磁盘不一致时以磁盘为准，并标注差异。

## 一、项目是什么

`verticalrenderingculling` 1.0.0，NeoForge 1.21.1，**纯客户端**模组，作为 Sodium 的附属。
起因：Y=320 以下客户端掉帧（服务端 TPS/MSPT 正常），1.18+ 世界很高但渲染距离仍是水平圆柱，
玩家为看不见的垂直方向几何买单。

玩家用规则描述「什么时候」「剔除哪一段垂直区间」，基线保留 BRD 式球体剔除：

```text
when y>=16 cull y<0
when y<-16 cull y>0
```

边界半开，跨界的区段保留（绝不切掉相机所在区段）。默认保守：暴力剔除默认关闭。

## 二、当前状态快照（本次核实）

| 项目 | 状态 |
| --- | --- |
| 源码 | 68 个 `.java`，完好，与 2026-12-03 收尾时一致（最新改动 12-03 23:26） |
| 编译 | `compileJava` + `compileSodium08Java` 两个单元，UP-TO-DATE 通过 |
| 单元测试 | **95 个，0 失败**（12-12 强制重跑确认） |
| 产物 | `build-vrc/libs/verticalrenderingculling-1.0.0.jar`，128,856 字节 |
| 游戏实例 | 12-03 之后 jar 曾被改名为 `.disabled`（12-10、12-12 日志零 VRC 痕迹）；**12-12 已重新启用并部署**为 `verticalrenderingculling-1.0.0.jar`（128,856 字节） |
| 实例配置 | 还在，12-03 23:30 最后写入：`bruteForce.enabled=true` 带两条规则，`lodTakeover.enabled=false`，`debug.showStats=true` |

## 三、环境漂移（12-03 之后实例被升级过）

| 组件 | 12-03 | 12-12 |
| --- | --- | --- |
| Sodium NeoForge | 0.8.13 | **0.8.15** |
| NeoForge | 21.1.241 | **21.1.268** |
| Reese's Sodium Options | — | 2.2.9（要求 Sodium ≥0.8.15） |
| Chloride | — | 2.0.2（第三方 Sodium 配置页美化，`chloride.mixin.json`） |
| 其它新增 | — | lightreconstruction 0.12.2、bettersounds 1.0.0 |

12-10 出现过两次加载崩溃，与 VRC 无关：`reeses_sodium_options` 要求 Sodium 0.8.15（当时还是
0.8.13）、`fabric_api_base` 要求 NeoForge ≥21.1.262（当时 21.1.248）。升级后已消失。

## 四、Sodium 0.8.15 兼容核对（javap 实测，本次）

从实例 jar 里取出内层 `net.caffeinemc.sodium-neoforge-0.8.15-mod.jar`，逐项比对模组依赖的符号：

| 符号 | 用途 | 0.8.15 |
| --- | --- | --- |
| `OcclusionCuller.isWithinRenderDistance(CameraTransform, RenderSection, float)` | 可见性 hook（`@Inject` HEAD） | 存在（private static） |
| `TaskQueueType.INITIAL_BUILD` / `queueSizeLimit()` | 预载队列 | 存在 |
| `ChunkUpdateTypes.INITIAL_BUILD` / `join(int,int)` / `isInitialBuild(int)` | 待更新掩码 | 存在 |
| `RenderSectionManager.{taskLists, sectionByPosition, level, renderDistance, cameraPosition, lastFrameAtTime}` | `@Shadow` 字段 | 全部存在 |
| `RenderSectionManager.update(Camera, Viewport, boolean)` / `updateChunks(boolean)` | 注入点 | 存在 |
| `RenderSection.{getChunkX/Y/Z, isDisposed, isBuilt, getRunningJob, getPendingUpdate, setPendingUpdate(int,long)}` | 预载目标筛选 | 全部存在 |
| `api/config/ConfigEntryPoint.class` 存在、`client/gui/SodiumGameOptionPages.class` 不存在 | 分代检测 | 判为 `MODERN_08`，符合预期 |

**结论：0.8.15 与 0.8.13 在模组用到的面上没有签名变化，现有 jar 可以直接在 0.8.15 上跑。**

## 五、功能清单

- `culling/`：`CullingEngine` + `CullingRule` + `RuleSet` + `CullingDecision`；
  `SphereCullRule`（BRD 椭球，`defaultSphere.*`）、`VerticalBandCullRule` + `YTrigger` + `RuleParser`
  （暴力 Y 带，`bruteForce.*`）；
  `CullingContextCache` 按线程缓存上下文，`CullingStats`/`CullingTrace` 走 F3。

  > 12-12 清理：`CullingTarget`（BLOCKS/DH_LOD）这个维度、`DhHorizontalKeepRule`、
  > `bruteForce.applyToDistantHorizons`、`distantHorizons.enabled`/`.keepHorizontalLods`/`.priority`
  > 与 F3 的 `dhLod` 计数都已删除——它们从来没有生产调用点。DH 侧只剩方案 A。
- `preload/`：`PreloadPlanner`/`Plan`/`Cursor`/`Band`/`Session`/`Request`/`WarmPort`。模型
  `w=round(lead×scale)`、`P=clamp(1-d/w,0,1)`、`R=floor(rd×P)`、`L=2R+1`、`budget=ceil(max×P)`；
  `AGGRESSIVE 1.0 / BALANCED 0.6 / CONSERVATIVE 0.3` 只决定「多早开始」，不是最终覆盖。
- `compat/sodium/`：`SodiumCompat.detect()` 分代（`MODERN_08` / `LEGACY_06_07` / `NONE`），
  `VrcMixinPlugin` 按分代 + 类存在性双判定装**恰好一套** adapter；0.8 那套独立 `sodium08`
  source set，对着真实 0.8 jar 编译。
- `compat/dh/`：`DhCompat`（反射探测，零 DH 类型）、`DhTakeoverHook`（只订阅
  `DhApiAfterDhInitEvent`）、`DhLodTakeover`（`overdrawPreventionRadius().setValue/clearValue`）。
- `client/gui/`：`StrategyListScreen` / `StrategyEditScreen` / `RenameStrategyScreen`，
  策略按优先级降序、并列成组整组上下移，球形剔除作为不可编辑条目参与排序。
- Sodium 菜单：0.8 走 `Sodium08ConfigEntryPoint`（`sodium:config_api_user`），0.6/0.7 走
  `SodiumGameOptionPagesMixin` 追加 `OptionGroup`。

## 六、关键技术决策（含否决）

- **否决 BRD 式「调 overdraw 假装垂直剔除」**：那样远处 LOD 的垂直方向仍然存在。
- **否决 Better Fps - Render Distance**：压扁渲染形状，low 帧更差，光影阴影错误，不支持 DH。
- **否决反射桥 `SodiumBuildQueue`**：改为两套 typed mixin + 独立 source set。
- **否决方案 B（`IDhApiCullingFrustum` 收窄 Y 带）**：`intersects` 拿不到列自己的 Y，收窄包围盒
  等于对 DH 撒谎，DH 会按子区间判定**整列**，转视角整列闪断出洞。代码/配置/lang 已整体撤除，
  负结果写进 `DH-ANALYSIS.md` 第 9 节、`ROADMAP.md` 标为「已试并撤除」。
- **方案 A（接管 DH overdraw）保留**，它是目前唯一有效且无副作用的手段。
- **雾保护只拦非球体规则**（否则高空边缘会留一圈悬空地形）。
- 预载公式由 `rd - ceil(d/16)` 改为 P×策略模型，策略只缩放窗口。

## 七、未完成 / 待实机验证

1. **DH 接管（方案 A）已实机验证通过（12-12）**。证据：日志出现 5 组
   `DH LOD takeover on: overdraw prevention -1.0 -> 0.05 while culling` /
   `DH LOD takeover off: overdraw prevention restored`，同期 `brute` 计数非零，
   目视空洞被 LOD 补上、转视角无闪断。细节见 `DH-ANALYSIS.md` 第 10 节。

   遗留（12-12 已处理）：`CullingTarget.DH_LOD` 没有生产调用点，
   `bruteForce.applyToDistantHorizons`、`distantHorizons.keepHorizontalLods` 与
   `DhHorizontalKeepRule` 全部空转，F3 `dhLod` 恒为 0 —— 这一整套已删除，DH 侧只留方案 A。
2. 转视角闪洞复验（方案 B 撤除后的那一轮，用户还没回来反馈）。
3. Stage 3 预载量化：Y=20 ↔ Y=-20 往返的最坏帧与 1% low，对比关预载。
   12-12 已把诊断补齐（`WarmOutcome` + F3 的 `notReady`），现在能区分「都建好了」与「跟不上」，
   差的就是这组数字。
4. ~~0.6/0.7 旧菜单实机~~ **12-03 21:48 已验证**（`legacy_06_07 (0.6.13)`，三个 legacy adapter
   全部装配、0.8 那个被跳过），用户确认进入游戏验证过；仅旧菜单自绘按钮的点击区域仍标未单独验。
5. 洞穴剔除联动（切 `caveCullingEnabled` 会触发 DH LOD 重载，需谨慎）。
6. **光影守卫（12-12 代码完成 + 实机目视通过）**：`ShadersCompat` 反射探测 Iris 的
   `IrisApi#isShaderPackInUse`，命中时只暂停 Y 轴策略规则（`shaders.pauseVerticalCulling`，
   默认 true），球形剔除 / DH 接管 / 预载的逻辑不动。BSL + Iris 1.8.14-beta + Sodium 0.8.15
   多环境目视无异常；日志 `Shader pack active: vertical strategy rules paused`，同期 `sphere`
   仍在剔、`brute` 归零。分析见 `DH-ANALYSIS.md` 第 11 节。
7. Stage 6：Fabric 移植（`verticalrenderingculling-fabric-1.21.1/` 目前只有 loom 模板，未动工）。
   注意 Embeddium 属于 Forge 1.20.1 分支的后期计划，1.21.1 主线不做。
8. 每列真实紧包围盒（需查 `terrainApi` 并把结果跨帧缓存，成本远高于省下的绘制，暂不做）。

## 八、构建与部署

```powershell
# 本机 Maven Central / maven.neoforged.net 不可达，全部离线构建
gradlew.bat build --offline --no-daemon --console=plain `
  -g .gradle-user -PvrcBuildDir=build-vrc `
  -Pneo_version=21.1.241 -PneoForge.neoFormRuntime.version=2.0.27
```

- 依赖 jar 放在工作区 `libs/`：Sodium 0.6.13、Sodium 0.8.13 `-code`、Sodium 0.8.14 config API、
  Distant Horizons API 3.3.3。
- 产物 `build-vrc/libs/verticalrenderingculling-1.0.0.jar`。
- 部署目标：`%APPDATA%\.minecraft\versions\1.21.1-NeoForge\mods\`，目前该文件名为
  `verticalrenderingculling-1.0.0.jar.disabled`。
- 编译目标仍是 `-Pneo_version=21.1.241`，实例跑 21.1.268；如要严格对齐可改这个参数重编。

## 九、下次会话怎么快速接上

1. 读本文件 + `ROADMAP.md`（阶段与勾选状态）+ `DH-ANALYSIS.md`（DH 结论与否决理由）。
2. 需要更早的细节时再检索 `上下文2026-12-03.md`（关键词：`方案 B`、`预载`、`闪洞`、`warm`）。
3. 改完必须 `gradlew build` 跑通 95 个测试再部署，jar 变了就覆盖 `mods` 目录并去掉 `.disabled`。
