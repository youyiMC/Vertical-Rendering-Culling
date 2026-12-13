# Stage 1 交付报告

日期：2026-12-02

## 交付内容

- 客户端入口：`VerticalRenderingCulling`（`dist = CLIENT`，注册客户端配置与配置界面）
- 规则引擎：
  - `CullingTarget`：`BLOCKS` / `DH_LOD`
  - `CullingDecision`：`PASS` / `CULL` / `KEEP`
  - `RuleSet`：按优先级裁决，支持 `KEEP_WINS` / `CULL_WINS`
  - `SphereCullRule`：BRD 风格椭球，默认垂直缩放 0.75
  - `VerticalBandCullRule` + `YTrigger` + `RuleParser`
  - `DhHorizontalKeepRule`：只保护水平环，垂直方向留给暴力规则
- 预载数学：`PreloadPlanner` / `PreloadPlan`
- 配置：NeoForge `ModConfigSpec`，中英双语 lang，内置配置界面
- **Sodium 性能页循环按钮**：`球形剔除：关 / 区段最近点 / 区段中心点`
  - 0.6/0.7：通过 `SodiumGameOptionPages.performance()` 的 RETURN Mixin 追加
  - 0.8+：通过 `@ConfigEntryPointForge` + `ConfigBuilder` 注册
  - 启动时用类路径资源检测 Sodium 分代，自动选择对应方案
- **Sodium 可见性 hook**：`OcclusionCuller.isWithinRenderDistance` 已接入规则引擎，
  按钮不再只是改配置，会实际影响可见区段；配置应用使用 `REQUIRES_RENDERER_UPDATE` 刷新。
- **渲染距离雾保护**：`CullingEngine` 保留渲染距离最外圈 32 格，避免把原版距离雾
  用来渐变的地形剔除掉；配置项 `fogGuard.enabled` / `fogGuard.blocks`。
- 文档：`docs/ROADMAP.md`、`docs/BRD-ANALYSIS.md`、`docs/SODIUM-API.md`
- 参考反编译：`.reference/brd-src`、`.reference/sodium-src`（工作区本地，不随项目发布）

## 规则语法

```text
when y>=16 cull y<0
when y<-16 cull y>0
```

也接受 `->` 和 `:`，例如：

```text
when y>=16 -> cull y<0
when y >= 16 : cull y < 0
```

边界语义：

- `cull y<0`：剔除完全位于 Y<0 的区段；跨越 0 的区段保留。
- `cull y>0`：剔除完全位于 Y>0 的区段；包含 Y=0 的区段保留。
- 这样不会把玩家所在/可见的区段切出空洞；跨越边界的工作交给 Stage 3 的渐进预载。

## DH 优先级默认值

- `bruteForce.priority = 100`
- `distantHorizons.priority = 50`

因此在垂直剔除区间内，暴力规则会剔除 LOD；区间外由 `DhHorizontalKeepRule` 保留水平环。
把 `distantHorizons.priority` 调到高于 100，即可完全保护 DH LOD，不再做垂直剔除。

## 验证结果

- `gradlew test`：**28 个测试全部通过**（JUnit 5）
  - `RuleParserTest` 5
  - `RuleSetTest` 5
  - `SphereCullRuleTest` 5
  - `SphereModeTest` 2
  - `PreloadPlannerTest` 5
  - `SodiumOptionsIntegrationTest` 1（0.6/0.7 循环按钮构建）
  - `SodiumCompatTest` 2（0.8 API 检测 + 0.8 入口点注解）
  - `CullingEngineTest` 3（雾保护环）
- `gradlew build`：**成功**
- 产物：`build-vrc/libs/verticalrenderingculling-1.0.0.jar`

## 运行时验证

- Sodium **0.6.13**：日志识别为 `legacy_06_07`，菜单与规则正常加载。
- Sodium **0.8.13**：日志识别为 `modern_08`，0.8 Config API 入口正常加载；雾保护环表现自然。
- 两次测试均未见本模组相关的 Mixin/ClassNotFound 错误。

## 本机构建注意事项

1. 本机 `maven.neoforged.net` 不可达，构建使用本地缓存的 NeoForge `21.1.241` 与 NFRT `2.0.27`：
   ```bash
   gradlew build --offline \
     -PvrcBuildDir=build-vrc \
     -Pneo_version=21.1.241 \
     -PneoForge.neoFormRuntime.version=2.0.27
   ```
   网络正常时不需要这些覆盖，项目默认仍是 `21.1.268`。
2. Windows 下 NFRT 用 javac 写 `package-info.class` 到 zipfs 会失败；已在
   `gradle.properties` 启用 `neoForge.neoFormRuntime.useEclipseCompiler=true`。
3. 沙箱对默认 `build/` 目录有删除保护，故本机使用 `-PvrcBuildDir=build-vrc`；
   正常环境直接用 `build/`。

## Stage 2 已提前完成的部分

- 已接入 Sodium 0.6.13 的 `OcclusionCuller.isWithinRenderDistance`。
- 已加入性能页三态循环按钮，并用真实 Sodium API 做了构建测试。
- 配置变更由 Sodium 的 `REQUIRES_RENDERER_UPDATE` 触发刷新。

## Stage 2 剩余待确认的取舍

1. 球体判定用“区段最近点”（当前）还是 BRD 的“区段中心”？两种都已实现，默认最近点。
2. 暴力剔除的跨界区段：当前保留；是否提供“整段剔除”的激进选项？
3. Sodium hook 每个 section 分配一个 `CullingContext`；是否需要按帧缓存以进一步降低分配？
4. DH 垂直剔除在 Stage 4 用 DH API 的 LOD 可见性层实现，还是先做兼容层？
