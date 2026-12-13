# Stage 3 交付报告

日期：2026-12-03

Stage 3 的目标是「消除跨越暴力剔除边界时的抽帧」。核心问题在 Stage 2 结尾已经定位：
Sodium 只为**遮挡遍历真正访问到的区段**建立网格，而被 Y 轴规则剔除的区段永远不会被访问。
于是玩家从 Y=16 掉到 Y=15 的那一瞬，整个下半世界要在同一帧里从头构建——这才是长帧的来源。
预载要做的就是把这件事提前，让跨边界只发生一次**可见性翻转**。

## 交付内容

### 1. 修正了预载模型（与 ROADMAP 对齐）

Stage 1 留下的 `PreloadPlanner` 用的是 `radius = rd - ceil(distance / 16)`，和 ROADMAP 里
记录的量化模型并不是同一个公式。本阶段按 ROADMAP / 设计讨论的模型重写：

```text
w   = round(leadDistanceBlocks * strategyScale)      // 窗口长度
P   = clamp(1 - d / w, 0, 1)                         // d = |cameraY - boundaryY|
R   = floor(renderDistanceChunks * P)
L   = 2R + 1
budget = ceil(maxSectionsPerFrame * P)
```

策略只缩放**窗口长度**，不改变最终覆盖范围：`P → 1` 时三档都会铺满整个渲染距离。
这样「激进」的含义是"更早开始"，而不是"铺得更远"，与 ROADMAP 的说明一致。

| 策略 | 系数 | lead=64 时的窗口 |
|---|---|---|
| AGGRESSIVE | 1.0 | 64 格 |
| BALANCED | 0.6 | 38 格 |
| CONSERVATIVE | 0.3 | 19 格 |

预算同样按 `P` 爬坡：刚进窗口时每帧只提交一两个区段，接近边界时才放开到配置上限。

### 2. 新增的游戏无关逻辑（可单测）

| 类 | 职责 |
|---|---|
| `PreloadStrategy` | 三档策略 + 窗口长度换算；非法值回落到 `BALANCED` |
| `PreloadPlan` | 一次计算的完整结果；`inactive()` 表示不要动 |
| `PreloadPlanner` | 上面的公式，纯数学 |
| `PreloadCursor` | 正方形环游标，`(2R+1)²` 个区块列，由近到远，零分配（`long` 打包 `dx/dz`） |
| `PreloadBand` | 把 Y 区间（可能是 `Integer.MIN_VALUE` 这种无界值）夹到世界高度并排成"离相机最近优先" |
| `PreloadRequest` / `WarmPort` | 一次预载所需的客户端数据 / 真正去建网格的出口 |
| `PreloadSession` | 编排：选计划、走环、控预算、退避重启 |

`PreloadSession` 的几条关键行为：

- **只有正在剔除的规则参与**。`trigger.isActive(cameraY)` 为假时不预载——那时没有东西被藏起来。
- 多条规则同时生效时取**半径最大**的那条定义行走的正方形；各条规则的 Y 行合并去重。
- 行按 `|sectionY - cameraSectionY|` 排序，并丢掉超出渲染距离的层（垂直方向也受球体约束）。
- 玩家chunk 变化或半径收缩时从中心重新开始走；走完一遍后隔 40 个 pass 才允许重走，
  避免边界上下横跳时反复扫同一个正方形。

### 3. Sodium 接入（`SodiumRenderSectionManagerMixin`）

```text
@Inject(method = "update", at = @At("TAIL"))         -> 清空本帧去重集合
@Inject(method = "updateChunks", at = @At("HEAD"))   -> 跑一次 PreloadSession
```

为什么是 `updateChunks` 的 HEAD：此刻 `createTerrainRenderList` 已经把 `taskLists` 重建好，
而 `submitSectionTasks` 还没跑，正是往队尾追加的时机。

`warm()` 的判定顺序（任何一条不满足就放弃）：

1. 区段 Y 在世界高度内；
2. `sectionByPosition` 里有这个 `RenderSection`（Sodium 已经跟踪了这个区块列）；
3. 没建成、没有在飞的任务；
4. 待处理类型不是 `null` 且不是 `INITIAL_BUILD`（**不碰 Sodium 已经排队的区段**）；
5. 本帧还没加过（`LongOpenHashSet` 去重）；
6. 区块数据已在客户端（`getChunk(x, z, false)` 非空）；
7. 该区段不是纯空气（`LevelChunkSection#hasOnlyAir`）；
8. `INITIAL_BUILD` 队列没到 Sodium 自己的上限（128）。

满足后：`setPendingUpdate(INITIAL_BUILD)` + 追加进 `taskLists.get(INITIAL_BUILD)`。
之后交给 Sodium 原有的 `submitSectionTasks` 去按它自己的预算调度——**预载不自己开线程、
不改构建预算、不提前加入可见列表**。

注意第 4 条允许 `pending == INITIAL_BUILD` 的区段被重新入队：Sodium 每帧重建队列，
预算不够时上一帧追加的条目会被丢掉，但 `pendingUpdate` 会留在区段上。允许重入队是让这些
区段还有机会被建；去重集合保证同一次队列存活期内不会重复。

### 4. 配置变化

| 键 | 变化 |
|---|---|
| `preload.strategy` | **新增**，`AGGRESSIVE` / `BALANCED` / `CONSERVATIVE`，默认 `BALANCED` |
| `preload.maxSectionsPerTick` | 重命名为 `preload.maxSectionsPerFrame`，语义改为「每客户端帧」 |

重命名的理由：预载跑在渲染帧里而不是 tick 里，旧名字会误导调参。旧键不再读取，升级后会回到默认值 32。

预载相关配置改为 `reload()` 时缓存到 `volatile` 字段，与 Stage 2 处理
`enabled` / `verticalScale` 的方式一致，避免每帧都走 `ModConfigValue#get()`。

### 5. 调试

`CullingStats.Snapshot` 增加 `preload` 计数，F3 那行变成：

```text
[vrc] culled N | sphere N | brute N | dhLod N | fogKept N | preload N
```

`preload` 是**本帧真正入队的区段数**。和 `brute` 一起看就能判断预载有没有在工作：
`brute` 高而 `preload` 恒为 0，说明该建的都建好了（正常），或者预载被某个前置条件挡住了（要查）。

## 事故与修正：Sodium 0.8 上无法进入存档（2026-12-03）

第一版 Stage 3 在真实整合包里**进存档直接崩溃**，与预载逻辑无关，是接入层的问题：

```text
Error loading class: net/caffeinemc/mods/sodium/client/render/chunk/ChunkUpdateType
  (java.lang.ClassNotFoundException)
MixinPreProcessorException: Attach error for
  verticalrenderingculling.mixins.json:sodium.SodiumRenderSectionManagerMixin
  during activity: [Transform -> Method warm(III)Z -> GETSTATIC ->
    ChunkUpdateType::INITIAL_BUILD]
```

原因：本机 `libs/` 里只有 **0.6.13** 的 jar，Stage 3 是照着它写的；而整合包用的是
**0.8.13**。Sodium 0.8 重写了区块构建管线，`ChunkUpdateType` 已经被
`ChunkUpdateTypes`（int 位掩码）+ `TaskQueueType`（队列键）取代。Mixin 在 attach 阶段就要
解析方法体里引用到的类型，于是 `ClassNotFoundException` 直接把 attach 打断，
`RenderSectionManager` 的类转换失败，世界加载随之终止。

要点：**这类错误不是"注入失败然后降级"，而是硬崩**。检测机制本身一直是好的
（`VrcMixinPlugin.onLoad` 里 `SodiumCompat.detect()` 按类资源分代，`SodiumGameOptionPagesMixin`
就是按代选的），问题在于**新增的 mixin 没参与这套选择**——它写成 `flavor != NONE`，
任何分代都注入，于是 0.8 上照样塞进了 0.6 的词汇表。

### 修正：按代检测 + 两套 typed adapter，各有独立编译单元

两代的类名相同但成员不兼容，而 javac 对同名类只能解析到其中一个 jar，所以两套 adapter
**不能放在同一个编译单元**里。做法：

```
src/main/java/...mixin/sodium/SodiumRenderSectionManagerMixin.java       -> 0.6/0.7，对着 0.6.13 编
src/sodium08/java/...mixin/sodium/Sodium08RenderSectionManagerMixin.java -> 0.8+，对着 0.8.13 编
src/main/java/...compat/sodium/SodiumPreloadSupport.java                 -> 两代共用的请求构造与前置检查
```

`build.gradle` 增加 `sodium08` source set：classpath = `main.output` + `main.compileClasspath`
（滤掉 0.6.13）+ 真实的 `sodium-neoforge-0.8.13+mc1.21.1-code.jar`，产物由 `jar` 任务合并进
mod jar。运行期由 `VrcMixinPlugin` 只装其中一套：

```java
private boolean legacyAdapter() {
    return SodiumCompat.useLegacyChunkAdapter(flavor, SodiumCompat.hasClass(LEGACY_UPDATE_TYPE));
}
private boolean modernAdapter() {
    return SodiumCompat.useModernChunkAdapter(flavor, SodiumCompat.hasClass(MODERN_QUEUE_TYPE));
}
```

分代是权威判据，类存在性只做佐证：Sodium 哪天再换一套词汇表，最坏结果是预载不生效，
而不是进不了存档。`SodiumCompatAdapterTest` 把这条规则钉死（含"两套绝不会同时生效"）。

两套 adapter 的差异只在队列交互，其余（请求构造、渲染距离裁剪、区块/空气检查）都在
`SodiumPreloadSupport` 里共用：

| 成员 | 0.6/0.7 adapter | 0.8+ adapter |
|---|---|---|
| 队列键 | `ChunkUpdateType.INITIAL_BUILD` | `TaskQueueType.INITIAL_BUILD` |
| 标记待构建 | `setPendingUpdate(ChunkUpdateType)` | `setPendingUpdate(mask, lastFrameAtTime)` |
| 待构建判定 | `pending == null \|\| pending == INITIAL_BUILD` | `pending == 0 \|\| isInitialBuild(pending)` |
| 在飞判定 | `getTaskCancellationToken() != null` | `getRunningJob() != null` |
| 队列上限 | `getMaximumQueueSize()` | `queueSizeLimit()` |

验证：`javap -c` 检查编译产物，两份 mixin 的方法体分别只引用各自那一代的词表——
0.6 那份是 `ChunkUpdateType`，0.8 那份是 `TaskQueueType` / `ChunkUpdateTypes.isInitialBuild(I)` /
`getRunningJob():ChunkJob`，说明 0.8 adapter 确实是对着真实 0.8 jar 编的，没有共享编译路径。

## 验证结果

- `gradlew build`：**BUILD SUCCESSFUL**，`compileJava` 与 `compileSodium08Java` 两个编译单元都通过
- `gradlew test`：**61 个测试全部通过**（Stage 2 是 40，本阶段 +21）
  - `PreloadPlannerTest` 7（重写：P×S 模型、窗口边界、三档收敛、预算爬坡）
  - `PreloadCursorTest` 5（新增：覆盖性、环序、收缩重启、增长续走、耗尽）
  - `PreloadBandTest` 5（新增：无界区间夹取、排序、空区间、世界外区间）
  - `PreloadSessionTest` 6（新增：规则未激活不预载、中心列优先、预算上限、
    非激活规则不参与、超距行被丢弃、无规则返回 0）
  - `SodiumCompatAdapterTest` 3（新增：两套 adapter 的选择规则、永不共存）
  - 其余 35 个沿用 Stage 2
- 产物：`build-vrc/libs/verticalrenderingculling-1.0.0.jar`

### 静态校验（代替实机）

用 `javap` 对着真实 `sodium-neoforge-0.6.13+mc1.21.1.jar` 和从整合包实例里解包出来的
**0.8.13** 各核对了一遍 `@Shadow` 与注入点：

| Shadow / 注入点 | 0.6.13 | 0.8.13 |
|---|---|---|
| `taskLists` | `Map<ChunkUpdateType, …>` | `Map<TaskQueueType, …>` |
| `sectionByPosition` | `Long2ReferenceMap<RenderSection>` | 同左 |
| `level` | `ClientLevel` | 同左 |
| `renderDistance` | `int` | 同左 |
| `cameraPosition` | `Vector3dc` | 同左 |
| `lastFrameAtTime` | 无（0.6 不需要） | `long` |
| `update` | `(Camera, Viewport, boolean)` | 同左 |
| `updateChunks` | `(boolean)` | 同左 |
| `RenderSection.isBuilt/isDisposed` | 有 | 有 |

各自编译产物也做了词汇表比对：0.6 那份只用 `ChunkUpdateType`，0.8 那份只用
`TaskQueueType` / `ChunkUpdateTypes` / `getRunningJob`。

## 实机结果（第一轮，2026-12-03 16:18）

整合包：Sodium 0.8.13 + NeoForge 21.1.248，`mods/verticalrenderingculling-1.0.0.jar`。

日志确认（第二轮，16:29，已带 adapter 选择日志）：

```text
Sodium modern_08: skipping SodiumGameOptionPagesMixin
Sodium modern_08: installing SodiumOcclusionCullerMixin
Sodium modern_08: skipping SodiumRenderSectionManagerMixin
Sodium modern_08: installing Sodium08RenderSectionManagerMixin
Vertical culling config loaded: 2 active rule(s), preload BALANCED (lead 64 blocks, 32 sections/frame)
```

- **没有任何来自 VRC 的 attach 错误**，0.8 那套 adapter 正常装上（日志里那两条
  `ClassNotFoundException` 分别是 `ApiStatus$ScheduledForRemoval` 与
  `AbstractScrollArea`，来自别的模组，与本模组无关）。
- **但这一轮什么也没被剔除**：配置里 `bruteForce.enabled = false`，生效的 2 条规则是
  球体 + DH 水平保护，Y 轴规则一条都没装。所以 `preload` 恒为 0 是**正确行为**
  ——没有暴力规则就没有可预载的边界。

⚠️ **16:18 那轮"Y=16↔15 没有卡顿"不能算 Stage 3 通过**：当时暴力剔除同样没开，
根本没有触发/解除剔除，也就没有翻转可卡。这条结论作废。

### 由此新增的诊断

1. `Config.warnAboutIgnoredBruteRules()`：当 `bruteForce.rules` 非空而
   `bruteForce.enabled = false` 时打一条 WARN，直接说明"规则被忽略、不会剔除也不会预载"。
2. 配置摘要改为列出**生效规则 id**，而不只是个数：
   `2 active rule(s) [sphere, dh-keep]`。
3. F3 行尾补 `(radius N)`（上一帧预载窗口的半径，0 表示窗口没开），并在垂直规则关闭时
   追加一行 `[vrc] vertical rules are OFF (bruteForce.enabled=false)`。

这三个都针对同一个坑：**"功能没生效"和"功能没实现"在界面上长得一模一样**。

### 修正：雾保护环不再覆盖球体规则

实机又暴露一个问题：关掉雾、往高处飞时，地形**不是从渲染边界开始收缩**，而是紧贴边界的
那一环原地不动、它内侧的一环先消失；悬停在某个高度就变成"边缘一圈悬空地面 + 中间一小块"，
地面看起来坑坑洼洼。

原因不是与 Sodium 冲突，是**本模组内部的规则打架**：

- 雾保护（`CullingEngine.isInsideFogGuardBand`）是"无条件保留"：只看**水平**距离落在
  渲染距离 − 32 格之外就 `return false`，完全不看垂直距离；
- 球体规则是 `(dx²+dz²)/Rh² + dy²/Rv² > 1`。往高飞时 `dy` 迅速变大、椭球在水平方向收缩，
  那一环本该被剔除，却被雾保护强行留下。

结果：边界环留下、内侧被剔 → 中间出现一圈空洞；悬停时那圈地面没有任何参照物，格外显眼。
同样的洞在暴力规则下也存在（`cull y<0` 会把地平线以下切掉，雾保护又把最外圈留成一条环）。

修正：雾保护只拦**非球体**规则（`kind() != SPHERE`）。它存在的意义是"别让 Y 区间规则
在地平线切出洞"，而球体规则本来就是用来切掉远处角落的，不该被它豁免。

```java
if (decision == CULL) {
    if (guardBand && trace.kind() != CullingKind.SPHERE) { ...keep...; return false; }
    ...cull...
}
```

新增两个测试把这条钉住：`fogGuardDoesNotRescueSectionsFromTheSphereRule`、
`fogGuardStillProtectsAgainstVerticalBands`。

**仍然会看到的两种粗糙**（都是设计使然，不是 bug）：

1. 相机周围 3×3×3 的 `addNearbySections` 不经过任何规则，永远渲染——所以最中心那小块
   不会跟着消失；
2. 判定以 16×16×16 区段为单位，边界只能按 16 格量化，不会是一条平滑曲线。

顺带修掉的噪声：一次配置修改会打印 4~6 行相同的 `config loaded`（NeoForge 对单次改动会
发多次 `ModConfigEvent`，文件监听器保存后又发一次）。`Config.logIfChanged` 现在按
「生效规则 / 球体模式 / 预载参数」的签名比较，只有真正变化时才打印。

### 还没测的

1. `debug.showStats` 关着，所以看不到 `preload` 计数——无法确认预载到底排了多少活。
2. 没有 1% low 数据，只有"手感上不卡"。
3. **原症状（Y=320 上下帧数差异）属于 Stage 1/2 的球体剔除，不是预载**。预载只影响
   *规则边界翻转* 的那一下。要验证原症状，应该把暴力规则关掉、只用球体剔除，
   分别在 Y=300 与 Y=250 站定，比较 F3 帧数与 `[vrc] culled` 计数。

## 剩余：Stage 3 的实机验证

需要真实客户端，用 F3 的 `preload` 计数即可判断：

1. 打开 `debug.showStats`，把规则设成 `when y>=16 cull y<0`，站在 Y=40。
   - 从 Y=80 往下走时，`preload` 应从 0 开始爬升；接近 Y=16 时达到 `preload.maxSectionsPerFrame`。
   - 在 Y=40 静止不动时，`preload` 应该在几秒内掉到 0（正方形里该建的都建完了）。
2. 从 Y=20 下落到 Y=-20 再返回，记录最坏帧时间与 1% low，和关掉 `preload.enabled` 对比。
   - 预期：开启时跨越那一下的长帧消失；1% low 不恶化。
3. 分别用 Sodium **0.6.13** 与 **0.8.13**（整合包实际版本）各跑一次，确认无 Mixin 应用失败。
   0.8 那次要确认日志里装的确实是 0.8 那套（`Sodium08RenderSectionManagerMixin`），
   没有出现 0.6 词汇表的 `ClassNotFoundException`。
4. 若 `preload` 长期为 0 而 `brute` 很高，按上面 `warm()` 的判定顺序找是哪一条挡住了
   （最常见的是区块数据还没到客户端）。

## 本阶段发现的取舍

1. **预载和可见区段抢同一个预算。** 我们只往 `INITIAL_BUILD` 队尾追加，Sodium 的
   `submitSectionTasks` 从头开始取，所以可见区段的构建永远排在预载前面 —— 这是想要的行为，
   但也意味着渲染距离很大时预载可能长期拿不到预算。真出问题时的调节方向是把
   `preload.maxSectionsPerFrame` 提高，而不是改这里。
2. **预载不做"要不要建"的显式判断，只做"值不值得建"。** 纯空气、区块未到、已建成三种情况被跳过，
   但"这个区段将来是否真的可见"没有判断——因为球体剔除会把一部分预载结果最终也剔除掉。
   多建一点换来确定性，比精确预测便宜。
3. **`INITIAL_BUILD` 队列上限 128 是我们的硬边界。** 到达上限就放弃本帧剩余名额，
   不会去动 `REBUILD` 队列（那会打乱 Sodium 的优先级语义）。
4. **穿维度/传送时靠 `cameraPosition` 变化自然收敛**，没有额外监听事件：中心 chunk 一变大就会重走，
   旧的行程在 40 个 pass 内被替换掉。若将来发现传送后会短暂预载错误位置，再补一个 `ClientLevel` 变化钩子。

## 12-12 补充：把「预载跟不上」变成可观测

原先 F3 只有 `preload N (radius R)`，而 `N=0` 有两种完全不同的含义：窗口内都建好了，或者
预载想建却拿不到区块数据。两种情况下 F3 一模一样 —— 与 `STAGE-1` 那次的「功能没生效 vs 功能没实现
长得一样」是同一个毛病。

改法：`WarmPort.warm` 从 `boolean` 改成返回 `WarmOutcome`：

| 返回值 | 含义 |
| --- | --- |
| `QUEUED` | 本 pass 真的入队 |
| `ALREADY_READY` | 已建成、正在建、或本 pass 已经入过队 |
| `MISSING_DATA` | 客户端还没有这一段的区块数据，下一个 pass 再试（唯一的「跟不上」） |
| `EMPTY` | 纯空气，建了也白建 |
| `BLOCKED` | 超出世界高度，或 Sodium 的队列已满 |

`PreloadSession` 把 `MISSING_DATA` 累计成 backlog，F3 变成
`preload N (radius R, notReady M)`。判读规则：`N=0 且 M=0` 是「都建好了」，`N=0 且 M>0` 才是
「跟不上」，这时该调高 `preload.maxSectionsPerFrame` 而不是怀疑逻辑。

`SodiumPreloadSupport.isRenderable` 相应拆成 `state()`，区分 `MISSING_CHUNK` / `EMPTY` /
`OUT_OF_BOUNDS`（原来三者都返回 `false`，正好是这次需要分开的东西）。两个分代的 mixin 同步改动。
新增 4 个单测覆盖 backlog 的计数、每 pass 重算、窗口关闭时归零。