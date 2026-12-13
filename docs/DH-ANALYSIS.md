# Distant Horizons 调研：让 LOD 接管被剔除的内容

调研对象：`DistantHorizons-3.3.3-1.21.1-fabric-neoforge.jar`（DH 3.3.3，API v3）。
反编译产物：`.reference/dh-src`（本地，不随项目发布）。

结论先说：**不需要自己合成画面**。DH 本来就把 LOD 画在 vanilla 方块层**之前**，被剔除的区块
下面自然露出 LOD。真正挡住接管的是 DH 的**近裁剪面（overdraw prevention）**，而它是可写配置。

## 1. 剔除接口：`IDhApiCullingFrustum`

```java
void update(int worldMinBlockY, int worldMaxBlockY, DhApiMat4f worldViewProjection);
boolean intersects(int lodBlockPosMinX, int lodBlockPosMinZ, int lodBlockWidth, int lodDetailLevel);
```

绑定方式：`DhApi.overrides.bind(IDhApiCullingFrustum.class, impl)`；DH 自己在
`RenderBufferHandler` 构造时若没找到就绑一个 `DhFrustumBounds`。因此我们要在 DH 初始化完成后
绑定，用一次性事件 `DhApiAfterDhInitEvent`（`DhApiEventRegister.on(...)`）。

调用点：`RenderBufferHandler.buildRenderList()`，每个可见 `LodRenderSection` 调一次。

**关键限制**：`intersects` 只拿 X/Z/宽度/细节等级，**没有 Y**。DH 内置实现
`DhFrustumBounds` 是这样组盒子的：

```java
Vector3f lodMin = new Vector3f(lodBlockPosMinX, this.worldMinY,  lodBlockPosMinZ);
Vector3f lodMax = new Vector3f(lodBlockPosMinX + lodBlockWidth, this.worldMaxY, lodBlockPosMinZ + lodBlockWidth);
return this.frustum.testAab(lodMin, lodMax);
```

也就是说，**一列的包围盒在垂直方向恒为 `update()` 传进来的世界高度范围**。推论：

- 我们能在 `update()` 里把 Y 范围**收窄**，从而让视锥只在"未剔除的高度带"内测试 —— 这能减少
  剔除带内的 LOD 绘制，但**只能整列丢**，不能只丢某列的地下半段。
- 换句话说：**这条接口适合"少画"，不适合"补洞"**。补洞靠下面的渲染顺序。

## 2. 渲染顺序：接管是天然的

DH 在 `LevelRenderer.renderSectionLayer` 的 **HEAD** 注入（`MixinLevelRenderer`）：

```java
if (renderType.equals(RenderType.solid()))     ClientApi.INSTANCE.renderLods();
else if (renderType.equals(RenderType.translucent())) ClientApi.INSTANCE.renderDeferredLodsForShaders();
if (renderType.equals(RenderType.cutout()))    ClientApi.INSTANCE.renderFadeOpaque();
else if (renderType.equals(RenderType.tripwire())) ClientApi.INSTANCE.renderFadeTransparent();
```

`renderSectionLayer` 正是原版画某一层方块时调用的方法，HEAD 注入意味着**先画 LOD，再画 vanilla**。
所以：vanilla 存在的地方会盖住 LOD（深度测试），**vanilla 被剔除的地方，底下那层 LOD 就露出来了**。

这就是"平滑接管"的全部机制 —— 前提是 LOD **确实被画了**。

## 3. 真正的拦路虎：近裁剪面 = `vanillaRenderDistance × overdrawPrevention`

`RenderUtil.getNearClipPlaneInBlocks()` → `getNearClipPlaneDistanceInBlocks(overdraw)`：

```java
int vanillaBlockRenderedDistance = chunkRenderDistance * 16;
nearClipPlane = vanillaBlockRenderedDistance * overdrawPreventionPercent;   // 下限 1 格
// 再按 FOV/宽高比换算成相机空间距离
```

这个值被写进 DH 自己的投影矩阵（`setDhProjectionMatrix` → `setClipPlanes`），所以
**近于该距离的 LOD 直接被裁掉**。默认 `overdrawPrevention = -1`（自动）：
渲染距离 ≤2/≤4/≤6/≤10/其它 → 0.2/0.3/0.6/0.8/0.9。

DH 自己的注释已经把我们的问题写出来了：

> Higher values will prevent LODs from rendering behind vanilla blocks at a higher distance,
> **but may cause holes in the world. Holes are most likely to appear when flying through
> unloaded terrain.**

我们主动剔除 vanilla 区块，等价于"制造 unloaded terrain"，于是出现洞。

## 4. 可写：`overdrawPrevention` 运行期能改

API：`DhApi.Delayed.configs.graphics().overdrawPreventionRadius()` 返回
`IDhApiConfigValue<Float>`（`setValue(T, String apiUserDisplayName)` / `clearValue()`）。

写入是否生效取决于 `ConfigEntry.getAllowApiOverride()`；`ConfigEntry.Builder` 里
`tmpUseApiOverwrite` **默认为 true**，而 `overdrawPrevention` 用的是普通 builder，
所以 `setValue(0.05f, "Vertical Rendering Culling")` 会被接受。

`setValue` 走的是 `setApiValue()`：只设内存里的 `apiValue`，**不写配置文件**，
`getTrueValue()` 仍返回文件值 —— 正适合"临时把近裁剪面压下来，退出时恢复"。

`caveCullingEnabled()` / `caveCullingHeight()` 同样可写，但它们挂了
`ReloadLodsConfigEventHandler`，改动会触发 LOD 重载（有卡顿），只能做一次性切换。

## 5. 方案对比

| 方案 | 做法 | 代价 | 结论 |
|---|---|---|---|
| **A. 压低 overdraw** | 有活动剔除时把 `overdrawPrevention` 设到 ~0.05，退出时 `clearValue()` | LOD 在全视距内都被绘制（overdraw 增加），远处平原可能有 LOD 穿出 | **推荐先做**：纯 API，无 DH mixin |
| B. 收窄 frustum 的 Y 范围 | 自己实现 `IDhApiCullingFrustum`，`update()` 传入未剔除的高度带 | 只能整列丢；对补洞没有帮助 | 作为 A 的省流补充，可后置 |
| C. 屏幕空间检测黑洞再压 near clip | 读深度找"天空 + 应有地形"的像素 | 实现复杂、延迟一帧 | 不做 |
| D. 雾/淡入 | `DhApiMutableFogRenderParam`、`vanillaFadeMode` | fade 是**距离**维度，不是 Y 维度 | 只能缓解接缝，不能补洞 |

**推荐**：A 为主，B 作为可选优化，D 只用于遮接缝。

## 6. 风险清单

1. **Iris 阴影 Pass**：DH 用 `IDhApiShadowCullingFrustum`（默认 `NeverCullFrustum`）。我们的垂直
   剔除同样影响阴影贴图的几何；`update()` 里应检测阴影 pass 并放宽，否则阴影缺块。
2. **洞穴剔除**：`caveCullingEnabled` 会移除地下 LOD 面。玩家在地下时想看到"被剔除的地表"没问题；
   但想看到"被剔除的地下"就需要它关闭 —— 而关闭会触发 LOD 重载。建议只作为配置项暴露，不自动切。
3. **overdraw 成本**：near clip 压到 0.05 后，DH 会把 LOD 画到几乎贴脸。渲染距离越大，overdraw
   越贵。需要一个可调下限（默认 0.05）并在 F3 上能看到当前生效值。
4. **API 覆盖的可见性**：`setValue` 会打一条 DH 日志（"config was set by ... via API"），
   属正常行为，需在文档里说明，避免用户误判。
5. **版本漂移**：本方案只依赖公开 API（`IDhApiCullingFrustum` / `IDhApiConfigValue` /
   `DhApiAfterDhInitEvent`），不 mixin DH 内部；升级 DH 大版本时最坏是接管失效，不会崩。

## 7. 实现计划（Stage 4）

1. `compat/dh/DhCompat`：软依赖检测（类存在性），未安装 DH 时完全不影响主流程。
2. `compat/dh/LodTakeover`：
   - 订阅 `DhApiAfterDhInitEvent`（一次性）拿 `DhApi.Delayed.configs`；
   - 每 tick 判断"当前是否有活动剔除"（`Config.engine()` 的 verticalBands + 玩家 Y 是否在触发带内）；
   - 有则 `overdrawPreventionRadius().setValue(minOverdraw, MODID)`，无则 `clearValue()`；
   - 记录原始值（含 `-1` 自动），只在状态翻转时写，避免每 tick 刷 DH 日志。
3. `compat/dh/VrcCullingFrustum`（可选，方案 B）：实现 `IDhApiCullingFrustum`，把
   `worldMinBlockY/worldMaxBlockY` 换成未剔除的带；阴影 pass 时退化为原范围。
4. 配置：`distantHorizons.lodTakeover.enabled`（默认 false）、`distantHorizons.lodTakeover.minOverdraw`（默认 0.05）。
5. 调试：F3 显示 DH 接管状态与当前 overdraw 值。

验收：

- 站 Y=40、规则 `when y>=16 cull y<0`，向下看：开启接管后应看到 LOD 地形而不是空洞；关闭后空洞重现。
- 关掉暴力剔除时，DH 配置应恢复为用户原值（`getTrueValue()` 不变）。
- 与 Iris 一起跑一次，确认阴影不缺块。

## 8. 实施记录（方案 A 已落地）

| 类 | 作用 |
|---|---|
| `compat/dh/DhCompat` | 反射探测 `com.seibel.distanthorizons.api.DhApi`，不加载任何 DH 类型 |
| `compat/dh/DhTakeoverHook` | 唯一订阅 `DhApiAfterDhInitEvent` 的类；一次性事件在"注册晚于触发"时会立即补发，因此不依赖加载顺序 |
| `compat/dh/DhLodTakeover` | 持有 `IDhApiConfigValue<Float>`，在剔除开始/结束时 `setValue` / `clearValue`，只在状态翻转时调用 |
| `culling/ActiveCulling` | 纯函数"某条 CULL 策略此刻是否生效"，被接管逻辑与单测共用 |
| `Config.anyVerticalCullActive` | 把上面的判断与 `enabled` / `bruteForceEnabled` 组合起来 |

配置：`distantHorizons.lodTakeover.enabled`（默认 **false**，overdraw 有成本，opt-in）、
`distantHorizons.lodTakeover.minOverdraw`（默认 `0.05`）。

F3 在开启时多两行之一：`DH LODs are covering the culled sections`（已接管）或
`DH LOD takeover armed (idle)`（待命）。

构建依赖：`libs/distanthorizons-api-3.3.3.jar`（从 DH 主 jar 抽出的 `api` + `coreapi` 包，
166 KB，`compileOnly`）。DH 缺失时 `DhCompat` 的探测失败，接管类永远不被加载。

尚未做的：阴影 pass 保护、洞穴剔除联动。

## 9. 方案 B 试过并已撤除（负结果）

目标：减少剔除带内 LOD 的绘制。试了两个方向，都不成立，代码已删除。

**方向一：把 `update()` 的 Y 范围缩成"仍可见的部分"。**
错在语义：DH 拿到的 Y 范围只是**这一列包围盒的上下界**（用于视锥测试），不决定列内画哪些几何。
收缩它既没裁掉剔除带内的几何，又可能在极端视角下丢掉"只露出剔除带"的列——而剔除带里的
LOD 正是方案 A 补洞的内容。

**方向二：缩成"被剔除的区间"。**
实测症状：**只是转动视角就出现频繁、突兀的地形空洞**。原因同样是包围盒在撒谎——
`intersects` 拿不到列自己的 Y，我们给的盒子必须包住这一列**可能画出的所有几何**。把盒子
缩成被剔除的那一段后，DH 会按"这一段是否在视锥内"来判定**整列**是否绘制；转动镜头时薄盒子
在视锥边缘反复进出，整列随之闪断，而它包含的可见部分也跟着消失。

**结论**：`IDhApiCullingFrustum` 无法表达"只剔除某一列的一部分"。任何把盒子收窄的做法都会
产生视角相关的整列闪断。方案 B 已从代码、配置与语言文件中移除。

若将来仍想省这部分绘制，唯一正确的前提是给每列一个**真实**的紧包围盒（该列地形实际的
最低/最高 Y），这需要逐列查询 `DhApi.Delayed.terrainRepo` 并做缓存——每帧数千列的查询成本
远高于它省下的绘制，因此暂不实施。当前减少 overdraw 的手段只有方案 A 的 near clip。

## 10. 方案 A 实机验证通过（2026-12-12）

环境：Sodium 0.8.15 + NeoForge 21.1.268 + DH 3.3.3，配置
`[distantHorizons.lodTakeover] enabled = true, minOverdraw = 0.05`。

日志证据（一个会话内反复开关，说明状态机与恢复路径都正确）：

```text
20:49:09  Distant Horizons LOD takeover ready (overdraw prevention = -1.0, api override true)
20:49:41  DH LOD takeover on: overdraw prevention -1.0 -> 0.05 while culling
20:58:27  DH LOD takeover off: overdraw prevention restored
20:58:41  DH LOD takeover on: overdraw prevention -1.0 -> 0.05 while culling
   ...（共 5 组 on/off 往返，最后一次 off 发生在退出时）
```

同时 F3 计数里 `brute` 持续有非零值（一次采样 `culled 35 (sphere 10, brute 25, fogKept 3)`），
确认「有剔除 → 接管开启 → 剔除结束 → 还原」整条链路成立，且 `clearValue()` 把 DH 的
`-1.0`（auto）原样还回去了。

**目视结论**：剔除带内的空洞被 DH LOD 补上，转视角无闪断。

### 12-12 清理：`CullingTarget` 这一维度已删除

方案 B 撤除后，DH 这一侧不再有「把 LOD 列交给规则引擎判定」的注入点，`CullingTarget.DH_LOD`
**从来没有生产调用点**。留着它造成三个空转的用户可见面：

- `bruteForce.applyToDistantHorizons`（默认 true）不起作用；
- `distantHorizons.keepHorizontalLods` / `.priority` 与 `DhHorizontalKeepRule` 只活在单测里；
- F3 与日志的 `dhLod` 计数恒为 0。

已整体删除：`CullingTarget` 枚举本身、`DhHorizontalKeepRule`、上面三个配置项、`dhLod` 计数，
以及规则接口里的 `targets()` / `appliesTo()`。**DH 侧现在只剩方案 A 一个入口**，F3 恢复为
`[vrc] culled N | sphere N | brute N | fogKept N | preload N (radius N)`。

若将来真要按规则剔 LOD，前提是先找到一个能表达「只剔除某一列的一部分」的注入点；
`IDhApiCullingFrustum` 已被证伪（见第 9 节），所以要另找入口，而不是把这条维度加回来。



## 11. 光影下接管能补到什么程度（仅限官方支持 DH 的光影包）

结论先说：**主画面能补，阴影不一定。**

Iris 给 DH 开了三个专用程序：`dh_terrain` / `dh_water`（主渲染）与 `dh_shadow`（阴影 pass），
其中 `dh_shadow` 在 shadow terrain / shadow water 之前运行，由光影包的 `dhShadow.enabled` 属性
控制开关（见 [Iris 的 DH 集成文档](https://github.com/irisshaders/docs/blob/45349a498f76df5472a68772ba715f926473224f/src/content/docs/current/Reference/Mod%20Support/distant_horizons.mdx)、
[Iris 的 DH 实现](https://deepwiki.com/IrisShaders/Iris/5.3-distant-horizons-integration)）。

| 通道 | 接管是否生效 | 说明 |
| --- | --- | --- |
| G-buffer / 主渲染 | **能** | LOD 走 Iris 管线并共享深度缓冲，被剔除的 vanilla 几何体留下的洞会被 LOD 画上；这正是方案 A 压低 overdraw 换来的近距离覆盖 |
| 阴影（shadow map） | **取决于光影包** | 只有在包里 `dhShadow.enabled = true` 时 LOD 才进 shadow map。很多包默认关闭（例如 [AuraLite 明确默认关，理由是保护原版地形阴影](https://modrinth.com/shader/auralite-shaders/version/a7vrc4Lw)），[Aetherstone 甚至明说阴影图与 DH 解耦](https://skinmc.net/project/aetherstone-by-tark-projects) |

因此「洞被 LOD 顶上」成立之后仍有两种可观察的副作用：

1. **漏影子**：被剔除的 vanilla 几何体既不在 gbuffer 也不在 shadow map 里，若 `dh_shadow` 关着，
   那片区域不再投影，远处会出现「地形在、影子不在」的对比失真。
2. **块状化**：LOD 是粗粒度几何，剔除边界附近的轮廓与阴影都更明显，靠近相机的几个区段尤其如此。

前提条件（缺一条都不成立）：DH 2.1+、Iris 1.7+、**光影包本身为 DH 写过支持**。

**12-12 更正**：先前把「Iris 1.8.14-beta 崩在 `SodiumGameOptions$PerformanceSettings`」当成 Iris 与
Sodium 0.8 **整条线**不兼容，方向错了。那次崩溃发生在 Sodium **0.8.13** 上；升级到 **0.8.15** 后
Iris 1.8.14-beta 能正常加载，DH 与 Iris 的事件绑定也成功：

```text
22:01:45  Iris: present; shader guard enabled
22:01:50  DH Ready, binding Iris event handlers...
22:01:50  DH Iris events bound.
```

所以准确说法是：**Iris 1.8.14-beta 需要 Sodium 0.8.15，用它配 0.8.13 会崩**，而不是上游整条线阻塞。

### 对 Stage 5 的含义

光影激活时的保守做法应当是「暂停垂直剔除」而不是「照剔不误」：因为按上面的分析，照剔的代价
不在画面（LOD 会补），而在阴影——而阴影失真正是玩家最容易一眼看出来的那类问题。
检测光影是否激活可走 Iris 的公开 API（反射软探测，与 `DhCompat` 同一套做法）。

### 12-12 实施：只降级垂直策略

按上面的结论落地，范围刻意收得很窄：

- `compat/shaders/ShadersCompat`：反射读 `net.irisshaders.iris.api.v0.IrisApi#getInstance` →
  `isShaderPackInUse()`。Iris 缺失时返回 `false`（**fail-open**：探测坏了绝不能悄悄关功能）；
  API 调用失败不缓存失败结果，因为 mod 构造期管线还没起来，一次早期失败不能锁死整个会话。
- `Config.setVerticalBandsSuspended`：每帧由 `ClientEvents.onFrameShaderGuard` 更新，只在状态
  翻转时打一行日志，并把状态同步给 `CullingEngine`。
- 暂停的粒度是 **`RuleSet` 跳过所有 `VerticalBandCullRule`**（CULL 与 KEEP 都跳，因为挂起的是
  整个策略系统而不是它的剔除半边）。球形规则、雾保护、DH 接管、预载的代码路径一概不动。
- 连带效果（不是额外改动）：`Config.anyVerticalCullActive` 在暂停时返回 false，所以 DH 接管
  不会为一个不存在的洞开启；预载找不到正在剔除的带，`runPass` 直接报 0，F3 不会显示成卡住。
- 配置 `shaders.pauseVerticalCulling`（默认 true），F3 加一行
  `vertical rules paused (shader pack active; baseline sphere still on)`。

### 实机结果（12-12，BSL v10.1.1 + Iris 1.8.14-beta + Sodium 0.8.15）

用户在多套环境下用 BSL 跑过，**目视未发现可见异常**。日志佐证了守卫确实按设计工作：

```text
22:01:45  Iris: present; shader guard enabled
22:01:50  Distant Horizons LOD takeover ready (overdraw prevention = -1.0, api override true)
22:03:54  Shader pack active: vertical strategy rules paused (baseline sphere still on)
22:04:25  [vrc] frame 7962: culled 286 (sphere 286, brute 0, fogKept 0), preloaded 0
22:04:55  [vrc] frame 9566: culled 131 (sphere 131, brute 0, fogKept 0), preloaded 0
```

要点：光影包激活后 **`sphere` 继续在剔（131~286 区段/帧），`brute` 归零**，正是「只降级垂直策略、
其它不动」的目标行为；同一会话里光影开启前 `LOD takeover on/off` 各出现过，说明接管链路仍然完整。
光影开启期间接管按设计保持 idle（没有 CULL 策略生效）。

**仍未覆盖**：光影包激活状态下垂直剔除照剔会怎样（阴影漏光），因为守卫默认把它停了。要验这条得把
`shaders.pauseVerticalCulling` 设成 false 再看——那是「确认 LOD 能否顶住阴影」的反向实验，不是
当前默认行为的一部分。