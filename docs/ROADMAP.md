# 阶段路线图

目标：NeoForge 1.21.1 客户端模组，作为 Sodium/Embeddium 的附属；以 BRD 的球体剔除为基线，
增加玩家自定义的 Y 轴暴力剔除、渐进预载、以及 Distant Horizons 兼容。每个阶段结束都可运行、
可讨论，再进入下一阶段。

## 设计边界

- **纯客户端**：服务端不安装，也不发送自定义包。
- **不修改世界数据**：只影响渲染可见性，不卸载区块、不修改方块。
- **默认保守**：暴力剔除默认关闭；同优先级冲突默认 `KEEP_WINS`，避免出现视觉空洞。
- **DH 水平方向不剔除**：只对 LOD 做垂直方向剔除；水平环由保护规则保留。
- **光影优先安全**：检测到 Iris/Oculus 阴影 Pass 时，垂直剔除可暂时让位（阶段 5）。

## Stage 1：核心引擎与配置（已完成）

交付：

- `CullingTarget` / `CullingDecision` / `CullingRule` / `RuleSet` / `CullingEngine`
- `SphereCullRule`（BRD 风格椭球）
- `VerticalBandCullRule` + `YTrigger` + `RuleParser`
- `DhHorizontalKeepRule`（只保护水平环，不做垂直判断）—— **12-12 已删除**，见 Stage 4 的清理记录
- `PreloadPlanner`（只做数学，不接触游戏）
- NeoForge `ModConfigSpec` 配置、双语 lang、配置界面入口
- Sodium 性能页循环按钮：`球形剔除：关 / 区段最近点 / 区段中心点`
- 渲染距离雾保护：保留最外圈 32 格，避免剔除掉雾渐变所依赖的地形
- JUnit 5 单元测试：解析、球体边界、优先级/平局、预载半径、Sodium 选项构建、雾保护

验收：

- 核心类可用纯 `javac` 编译（不依赖 Minecraft）。
- `gradlew test` 通过（需要能解析 NeoForge/JUnit 依赖）。
- 游戏内配置界面能看到分组与示例规则。

## Stage 2：Sodium 可见性接入（当前，代码完成，待运行时验证）

目标：让 Stage 1 的规则真正影响 Sodium 0.6.13 的可见区块集合。

- [x] 以 `compileOnly` 引入 Sodium NeoForge 0.6.13。
- [x] 自动检测 0.6/0.7（旧 GUI）与 0.8+（Config API），选择对应菜单适配器。
- [x] Mixin `OcclusionCuller.isWithinRenderDistance(CameraTransform, RenderSection, float)`：
  在 Sodium 原生圆柱判定后，用当前 `CullingEngine` 做二次判定。
- [x] 配置变更时由 Sodium 的 `OptionFlag.REQUIRES_RENDERER_UPDATE` 触发刷新。
- [x] 增加调试计数：本帧被球体/暴力规则剔除的 section 数（`CullingStats` + `debug.showStats` + F3）。
- [x] 按帧缓存 `CullingContext`，减少每个 section 的临时对象分配（`CullingContextCache`），
  同时把 `enabled` / `verticalScale` 从 config 读改成缓存的 `volatile` 字段。
- [x] 运行时 0.8 分代验证（2026-12-12，Sodium **0.8.15** + NeoForge 21.1.268）：日志
      `Sodium compatibility: modern_08 (version 0.8.15+mc1.21.1)`、
      `installing SodiumOcclusionCullerMixin`、`installing Sodium08RenderSectionManagerMixin`，
      无 attach 错误；F3 计数确认垂直规则真的在剔（一次采样 `culled 111 (sphere 100, brute 11)`）。
- [x] 运行时用 Sodium **0.6.13** 进游戏验证（旧菜单 + `ChunkUpdateType` 那套 adapter）：
      2026-12-03 21:48 那轮日志确认 `Sodium legacy_06_07: installing SodiumGameOptionPagesMixin /
      SodiumOcclusionCullerMixin / SodiumRenderSectionManagerMixin`、`skipping
      Sodium08RenderSectionManagerMixin`、`Sodium compatibility: legacy_06_07 (version 0.6.13)`，
      配置加载 4 条规则，游戏正常运行至退出。用户确认进游戏验证过。
      唯一仍未单独过眼的细节：旧菜单那个自绘按钮的点击区域（见 `STRATEGY-EDITOR.md` 遗留 1）

验收：

- 关闭暴力规则时，行为与 BRD 球体剔除一致。
- 打开示例规则后，Y=16 时 Y<0 的 section 不再进入可见列表。
- 配置切换不崩溃，不产生区块卸载/重载。

## Stage 3：渐进预载（代码完成，待运行时验证）

目标：消除跨越边界时的“抽帧”。详见 `STAGE-3-REPORT.md`。

问题根源：Sodium 只为遮挡遍历访问到的区段建网格，被 Y 轴规则剔除的区段永远不被访问，
因此边界翻转那一帧要一次性构建整个下半世界。

已定的量化模型：

```text
w = round(leadDistanceBlocks * strategyScale)   // 窗口长度（策略只缩放窗口，不缩放覆盖）
P = clamp(1 - d / w, 0, 1)                      // 0=刚进预载区，1=到边界
R = floor(renderDistanceChunks * P)             // 预载水平半径（区块）
L = 2R + 1                                      // 正方形边长（区块）
budget = ceil(maxSectionsPerFrame * P)          // 每帧预算随进度爬坡
```

`strategyScale` 三档：激进 `1.0` / 均衡 `0.6` / 保守 `0.3`。策略决定的是「多早开始铺开」，
不是最终覆盖范围 —— `P → 1` 时三档都会收敛到整个渲染距离。

- [x] `PreloadStrategy` / `PreloadPlan` / `PreloadPlanner`：按上面的模型重写
- [x] `PreloadCursor`：正方形环游标，由近到远，零分配
- [x] `PreloadBand`：Y 区间夹到世界高度，并按「离相机最近优先」排序
- [x] `PreloadSession`：选计划、走环、控预算；只有**正在剔除**的规则参与
- [x] Sodium 接入：`update` TAIL 清去重集合，`updateChunks` HEAD 追加初始构建队列
- [x] **按代检测 + 两套 typed adapter**：`VrcMixinPlugin` 用 `SodiumCompat.detect()` 的
  分代结果只装其中一套；0.6/0.7 与 0.8 的 `RenderSection`/`RenderSectionManager` 类名相同
  但成员不兼容，所以 0.8 那套放在独立 `sodium08` source set 里对着真实 0.8 jar 编译
  （首次上机因新 mixin 用 `flavor != NONE` 绕过了按代选择、在 0.8 上引用
  `ChunkUpdateType` 而进存档崩溃，详见 `STAGE-3-REPORT.md` 的「事故与修正」）
- [x] 防重复/防空转：去重集合、纯空气跳过、区块未到跳过、队列上限、走完一遍后 40 pass 才重走
- [x] F3 增加 `preload` 计数（本帧真正入队的区段数）
- [x] **12-12 增加 `notReady` 诊断**：`WarmPort.warm` 返回 `WarmOutcome`
      （`QUEUED` / `ALREADY_READY` / `MISSING_DATA` / `EMPTY` / `BLOCKED`），会话把
      `MISSING_DATA` 累计成 backlog。F3 变成
      `preload N (radius R, notReady M)` —— `preload 0 + notReady 0` 是「都建好了」，
      `preload 0 + notReady > 0` 才是「跟不上」
- [ ] 运行时验证：Y=20 ↔ Y=-20 往返的最坏帧与 1% low，对比关掉预载
- [x] **API 兼容核对（12-12，javap 实测）**：实例已升到 Sodium **0.8.15** / NeoForge 21.1.268；
      模组用到的符号（`TaskQueueType.INITIAL_BUILD`、`queueSizeLimit`、`ChunkUpdateTypes.*`、
      `RenderSectionManager` 的 6 个字段与 2 个方法、`RenderSection.*`）签名无变化，
      现有 jar 可直接跑。逐项清单见 `CONTEXT-RESTORE.md` 第四节
- [ ] 运行时验证：Sodium **0.8.15**（整合包当前版本）与 0.6.13 各跑一次，确认进存档、
      无 attach 错误，日志里能看到 `Progressive preload attached to the 0.8+ Sodium build queue`

验收：

- 从 Y=20 下落到 Y=-20 再返回，不出现明显长帧。
- 1% low 不因预载而恶化；必要时降低 `preload.maxSectionsPerFrame`。

## Stage 4：Distant Horizons 接管（方案 A 代码完成，待实机验证）

调研结论见 `DH-ANALYSIS.md`，三个关键事实：

1. **接管是天然的**：DH 在 `LevelRenderer.renderSectionLayer` 的 HEAD 先画 LOD，再画 vanilla 层；
   vanilla 被剔除的地方 LOD 自然露出。
2. **拦路的是近裁剪面**：DH 的近裁剪面 = `vanillaRenderDistance × overdrawPrevention`，
   该值以内的 LOD 直接被裁掉 —— 这正是"剔除后出现空洞"的原因。
3. **该值可运行期覆盖**：`DhApi.Delayed.configs.graphics().overdrawPreventionRadius().setValue(...)`
   （`setApiValue`，不写配置文件，`clearValue()` 即恢复）。

因此实现路径改为：剔除生效时临时压低 overdraw，取消时恢复；`IDhApiCullingFrustum` 只在需要
"少画剔除带内的 LOD"时作为可选优化（它拿不到 Y，只能整列丢）。

- [x] `DhCompat` 软依赖探测 + `DhTakeoverHook` 订阅 `DhApiAfterDhInitEvent`
- [x] `DhLodTakeover`：按"是否有 CULL 策略生效"翻转 DH 的 overdraw，`clearValue()` 恢复原值
- [x] `ActiveCulling` 纯函数 + 单测（keep 策略绝不触发接管）
- [x] 配置 `distantHorizons.lodTakeover.enabled`（默认关）/ `.minOverdraw`（默认 0.05）
- [x] F3 显示接管状态
- [x] ~~方案 B（收窄 frustum 的 Y 带）~~**已试并撤除**：`intersects` 没有 Y，把包围盒收窄会让
      DH 按子区间判定整列，转视角时整列闪断出洞。负结果与原因见 `DH-ANALYSIS.md` 第 9 节
- [x] **实机验证通过（2026-12-12）**：`enabled = true` 后日志出现 5 组
      `DH LOD takeover on: overdraw prevention -1.0 -> 0.05 while culling` /
      `DH LOD takeover off: overdraw prevention restored`，同期 `brute` 计数非零；
      目视剔除带内的空洞被 LOD 补上、转视角无闪断。详见 `DH-ANALYSIS.md` 第 10 节
- [x] ~~`CullingTarget.DH_LOD` 没有生产调用点~~ **12-12 已清理**：`CullingTarget` 整个维度、
      `DhHorizontalKeepRule`、`bruteForce.applyToDistantHorizons`、`distantHorizons.enabled` /
      `.keepHorizontalLods` / `.priority` 与 F3 的 `dhLod` 计数全部删除。DH 侧只剩方案 A 一个
      入口。要真正按规则剔 LOD，需要新的 DH 侧注入点（`IDhApiCullingFrustum` 已证伪，见第 9 节）
- [ ] 洞穴剔除联动（`caveCullingEnabled` 切换会触发 LOD 重载，需谨慎）

目标：水平 LOD 保留，垂直按规则剔除，优先级可配置。

设计备忘（尚未实现，但方向已定）：

- 接入点是 DH 的 **`IDhApiCullingFrustum`**（`update(worldMinBlockY, worldMaxBlockY, Mat4f)` /
  `intersects(lodBlockPosMinX, lodBlockPosMinZ, lodBlockWidth, lodDetailLevel)`），通过
  `DhApi.overrides.bind()` 替换默认实现。签名里已经带了世界高度区间，正好够做垂直判定；
  难点是 `intersects` 拿不到 LOD 自身的 Y 范围，需要从 DH 的数据层查询或缓存。
- **不要**改 `overdrawPreventionRadius` 来“假装”垂直剔除 —— 那是 BRD 的做法，远处 LOD 的垂直
  方向仍然存在（见 `BRD-ANALYSIS.md` 结论 3）。
- 视觉兜底设想：当原版区块被暴力剔除、但玩家在物理上仍能看到那片地形（例如大落差洞穴），
  允许 DH 的 LOD 顶替渲染，等真正到达加载高度再换成原版区块。可行性依赖两点：
  1. DH 的 LOD 渲染在原版地形之后，并带极小 depth bias，原版几何体存在时 LOD 不会抢在前面；
  2. Iris 会把原版与 LOD 的深度合并成一张深度缓冲，所以只要剔发生在可见性层，LOD 会自然接管。
- 冲突提醒：DH 自带的 `caveCullingEnabled` / `caveCullingHeight` 会先把地下 LOD 的面剔掉，
  做兜底时必须检测并临时绕过，否则会出现“兜底时无米下锅”的空洞。

- 以 `compileOnly` 引入 DH API，反射/软依赖加载，缺失时完全不影响主流程。
- ~~`DhHorizontalKeepRule` 保护水平环；`bruteForce.applyToDistantHorizons` 决定是否把
  暴力规则用于 `DH_LOD`。~~ **已删除（12-12）**：这两条从未有注入点，属于空转实现。
- ~~优先级：默认暴力规则（100）高于 DH 水平保护（50）……~~ 随 `DH_LOD` 目标一并删除。
- 不修改 DH 的 overdraw 配置来“假装”垂直剔除；垂直剔除必须发生在 LOD 可见性判定处。

验收：

- 开启 DH 且站在 Y=16 时，水平远处 LOD 仍在，Y<0 的 LOD 不再绘制。
- 关闭 DH 时无类加载错误。
- 与 BRD 的 DH 行为对比：BRD 只调整 overdraw，不真正垂直剔除；本模组应更彻底。

## Stage 5：光影、Embeddium 与体验

- [x] **光影守卫（12-12，代码完成，待实机）**：`ShadersCompat` 反射探测 Iris 的
      `IrisApi#isShaderPackInUse`，命中时只把 **Y 轴策略规则**暂停（`RuleSet` 跳过所有
      `VerticalBandCullRule`，CULL/KEEP 都跳），基线球形剔除、DH 接管、预载各自的逻辑不变；
      预载因为找不到正在剔除的带而自然停摆。配置 `shaders.pauseVerticalCulling`（默认 true）。
      F3 会多一行 `vertical rules paused (shader pack active; baseline sphere still on)`。
      依据见 `DH-ANALYSIS.md` 第 11 节：主画面由 `dh_terrain` 补齐，阴影取决于光影包的
      `dhShadow.enabled`（多数默认关），所以光影下照剔的代价是阴影而非画面。
      **实机通过（12-12，目视）**：BSL v10.1.1 + Iris 1.8.14-beta + Sodium 0.8.15 多环境跑过，
      无可见异常。日志确认 `Shader pack active: vertical strategy rules paused`，同时
      `[vrc]` 计数里 `sphere` 继续剔（131~286/帧）、`brute` 归零，即「只降级垂直策略」成立。
      顺带更正：先前记的「Iris 与 Sodium 0.8 不兼容」应为「Iris 1.8.14-beta 需要 0.8.15，
      配 0.8.13 才崩」。
- ~~Embeddium 兼容层~~ **已决定推迟**：Embeddium 属于 VRC 的 Forge 1.20.1 分支后期计划，
  1.21.1 主线不考虑。届时要注意它是 Sodium 的 fork、包名不同，现有 `SodiumCompat.detect()`
  会判成 `NONE`（静默不生效），需要单独的探测与 adapter。
- 配置界面分组、工具提示、规则语法校验提示。
- 可选调试 HUD：当前生效规则、预载半径、剔除计数。

验收：

- 开光影切换维度/进出洞穴不出现阴影错误。
- Embeddium 环境启动不崩溃；无 Sodium 时给出清晰提示而不是硬崩。

## Stage 6：Fabric 移植

- 复用 `culling` / `preload` 纯逻辑。
- 替换配置与事件层；Sodium Fabric 的 Mixin 目标与 NeoForge 版一致。
- 保持规则语法与配置键一致，方便整合包作者迁移。

## Stage 6：策略编辑器（2026-12-12 实机验证通过）

Sodium 0.8 选项页新增「Y 轴暴力剔除」开关与「剔除策略优先级配置…」按钮，后者打开独立 GUI：
按优先级降序排列、同优先级并列成组、整组上下交换优先级、球形剔除作为不可编辑条目参与排序、
左键编辑 / 右键重命名或删除 / 角落新建。详见 `STRATEGY-EDITOR.md`。

## 需要持续讨论的取舍

0. **雾保护的作用范围（已改）**：雾保护原本对球体规则也生效，导致高空中边缘留下一圈悬空地形
   （内侧被椭球剔除、外圈被无条件保留）。现在它只拦非球体规则。详见
   `STAGE-3-REPORT.md` 的「雾保护环不再覆盖球体规则」。
1. 球体剔除用“区段最近点”还是“区段中心”？当前用最近点，视觉更安全，性能略低。
2. 暴力剔除的边界区段：当前保留跨界区段；是否允许用户选择“更激进”的整段剔除？
3. 预载是否允许跨维度/跨传送门保留预算？
4. DH 优先级默认值：保护优先还是性能优先？
