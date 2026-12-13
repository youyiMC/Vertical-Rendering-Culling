# Stage 2 交付报告

日期：2026-12-03

Stage 2 的目标是「让 Stage 1 的规则真正影响 Sodium 的可见区块集合」。可见性 hook 与双代菜单
适配在 Stage 1 报告里已提前完成；本次收尾处理剩下三项：热路径分配、逐帧调试计数、双版本运行时验证。

## 交付内容

### 1. 逐帧缓存 `CullingContext`（ROADMAP Stage 2 第二项）

新增 `culling/CullingContextCache`。

Sodium 在**一次剔除遍历**里会对每个候选区段调用 `OcclusionCuller.isWithinRenderDistance`，
这些调用的相机坐标与 `maxDistance` 完全相同。因此第一次调用构建 `CullingContext`，其余全部复用。

- 缓存按线程隔离（`ThreadLocal`）：Sodium 未来版本可能把遍历挪到工作线程。
- 缓存键包含 `CullingEngine` 实例：配置重载会产生新引擎，旧上下文不会跨配置存活。
- `renderDistanceChunks` 仍按 `maxDistance / 16` 反推，并保留原版下限 2 区块。

### 2. 去掉热路径上的配置读取

`Config.enabled()` 和 `Config.sphereVerticalScale()` 原先每次调用都走
`ModConfigSpec.ConfigValue#get()`，而这个方法**每个区段**都会被调用一次。
现在两者在 `Config.reload()` 里写入 `volatile` 字段，hook 只做字段读。

### 3. 调试计数（ROADMAP Stage 2 第一项）

- `culling/CullingKind`：`SPHERE` / `BRUTE` / `PROTECT` / `OTHER`。`CullingRule` 新增
  `default kind()`，`SphereCullRule` 返回 `SPHERE`，`VerticalBandCullRule` 返回 `BRUTE`，
  `DhHorizontalKeepRule` 返回 `PROTECT`。用枚举而不是匹配规则 id 字符串，避免
  `CullingStats` 依赖具体规则类。
- `culling/CullingTrace`：线程本地、可复用的输出槽，记录胜出规则 id 与 kind。
  不需要诊断时传 `null`，整条路径保持零分配。
- `culling/CullingStats`：每帧计数 `culled / sphere / brute / dhLod / fogKept`。
  未开启时只多一次布尔读；开启后用 `LongAdder`，因为 Sodium 可能多线程评估。
- `client/ClientEvents`：`RenderFrameEvent.Pre` 每帧调用一次 `beginFrame()`（帧边界，不是 tick 边界），
  `CustomizeGuiOverlayEvent.DebugText` 把统计追加到 F3 左列，另每 10 秒打一条 DEBUG 日志。
- 配置 `debug.showStats`（默认 `false`），中英双语 lang 已补。

雾保护命中单独计为 `fogKept`，并通过 trace 报告 `ruleId == "fog-guard"`，
这样「规则想剔除但被雾保护拦下」和「规则本来就没命中」在数据上可以区分。

### 4. 热路径前后对比

| 每个候选区段 | 改前 | 改后 |
|---|---|---|
| `Config.ENABLED.get()` | 1 次 config 读 | 1 次 volatile 字段读 |
| `Config.SPHERE_VERTICAL_SCALE.get()` | 1 次 config 读 | 1 次 volatile 字段读 |
| `new CullingContext` | 每次分配 | 每帧一次（缓存命中） |
| `new SectionBounds` | 每次分配 | 每次分配（未改，见下方取舍） |
| trace 槽 | 无 | 关闭时 `null`，零成本；开启时线程本地复用 |

## 验证结果

- `gradlew build`：**BUILD SUCCESSFUL**，`compileJava` / `compileTestJava` 均通过。
- `gradlew test`：**40 个测试全部通过**（上一阶段 28 → 40，0 失败 0 错误）
  - `CullingContextCacheTest` 5（新增：复用、相机变化、渲染距离变化、引擎替换、2 区块下限）
  - `CullingStatsTest` 5（新增：按 kind/target 计数、帧重置、关闭时不计、经 trace 记录、雾保护单列）
  - `RuleSetTest` 7（新增 2：trace 报告胜出规则、无规则命中时 trace 为空）
  - 其余沿用：`RuleParserTest` 5、`CullingEngineTest` 3、`SphereCullRuleTest` 5、
    `PreloadPlannerTest` 5、`SphereModeTest` 2、`SodiumOptionsIntegrationTest` 1、`SodiumCompatTest` 2
- 产物：`build-vrc/libs/verticalrenderingculling-1.0.0.jar`

## 剩余：Stage 2 第三项（双版本运行时验证）

需要在真实客户端里做，工具是本阶段新增的 F3 统计：

1. 打开 `debug.showStats`，站在 Y=40 附近看 `[vrc] culled / sphere / brute` 三个数是否随视野变化。
2. 沿示例规则 `when y>=16 cull y<0` 下降到 Y=16 以下，`brute` 计数应明显上升、`sphere` 基本不变。
3. 分别用 Sodium **0.6.13** 与 **0.8.14** 各跑一次，确认：
   - 日志里的分代识别分别为 `legacy_06_07` / `modern_08`；
   - 无 Mixin 注入失败；
   - 帧时间没有因为统计而变差（关掉 `debug.showStats` 应无差别）。

## 本机构建注意事项（更新）

本机 `maven.neoforged.net` 与 Maven Central 均不可达，且 DSH 沙箱禁止写
`%USERPROFILE%\.gradle`，因此 `gradlew.bat` 会在创建 wrapper 锁文件时直接失败。
可用的构建方式是用本机已解包的 Gradle 发行版，并把 Gradle 用户目录放进工作区：

```powershell
$g = 'C:\Users\youyi\.gradle\wrapper\dists\gradle-9.2.1-bin\2t0n5ozlw9xmuyvbp7dnzaxug\gradle-9.2.1\bin\gradle.bat'
$a = @('build','--offline','--no-daemon','--console=plain','-g','.gradle-user',
       '-PvrcBuildDir=build-vrc','-Pneo_version=21.1.241',
       '-PneoForge.neoFormRuntime.version=2.0.27')
& $g @a
```

要点：

- `.gradle-user` 里的模块缓存是从 `%USERPROFILE%\.gradle\caches\modules-2` 拷贝来的（约 251 MB），
  否则 `--offline` 连 foojay 与 moddev 插件都解析不到。
- 参数必须用数组 splat 传递：`pwsh` 直接内联 `-Pneo_version=21.1.241` 会被拆成
  `-Pneo_version=21` 和 `.1.241`，Gradle 会报 `Task '.1.241' not found`。
- `Couldn't open current thread, error = 5` 是 Gradle 文件监听线程在沙箱里的报错，
  不影响构建结果，Gradle 仍报 BUILD SUCCESSFUL。
- 网络正常的环境不需要任何覆盖，直接 `gradlew build`。

## 本阶段发现的取舍

1. **`SectionBounds` 仍然每次分配。** 它是不可变 record，被 `CullingRule#evaluate` 以接口参数
   传入，通常能被 C2 内联并标量替换，所以这次没有改成可变对象 —— 共享可变实例一旦被某条规则
   持有就会静默出错。如果 profile 显示这里确实是热点，再考虑加一条「原始 int 参数」的重载路径。
2. **统计以「帧」为单位而不是「剔除遍历」**，因此 `RenderFrameEvent.Pre` 必须只触发一次。
   若将来支持多窗口/VR 多相机，需要改成按相机计数。
3. **`dhLod` 计数目前恒为 0**，因为 Stage 4 还没把 DH 的 LOD 可见性接进同一个引擎。
   计数器先就位，Stage 4 接上后自然会有数。
