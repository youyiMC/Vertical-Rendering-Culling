# Vertical Rendering Culling

**Client-side vertical render culling for Minecraft 1.21.x on NeoForge, built as a Sodium addon.**

[![License: GPL-3.0](https://img.shields.io/badge/License-GPL--3.0-blue.svg)](LICENSE)
[![Minecraft](https://img.shields.io/badge/Minecraft-1.21.x-green.svg)](#compatibility)
[![NeoForge](https://img.shields.io/badge/NeoForge-21.1%20--%2021.11-orange.svg)](#compatibility)

---

## English

### The problem

Minecraft 1.18+ made the world 384 blocks tall but left the render distance a **horizontal
cylinder**. A player at Y=320 still pays for every underground section below them, and a player
at Y=-50 still pays for the surface. On big modpacks that shows up as a hard frame-time cliff:
the same spot drops frames below a certain Y and recovers immediately above it, while server TPS
and MSPT stay completely normal.

VRC lets you say **when** a vertical region should be culled and **which region** should be
culled, instead of living with the cylinder.

### What it does

- **Baseline sphere** — a BRD-style ellipsoid around the camera (BRD = Better Render Distance).
  Safe by default; no rules required.
- **Y-band strategies** — user-defined rules such as `when y>=16 cull y<0`, with priority,
  keep/cull actions and a graphical editor (drag priority groups, rename, delete).
- **Progressive preload** — sections that a Y-band rule is currently hiding are queued for an
  ahead-of-time build *before* you cross the boundary, so crossing is a visibility flip instead
  of a build storm. Window length, strategy and per-frame budget are configurable.
- **Fog guard** — keeps the outermost ring of the render distance so vanilla distance fog still
  has terrain to blend into.
- **Distant Horizons handoff** — while a strategy is culling, DH's overdraw prevention is
  lowered so its LODs render close enough to cover the holes this mod opens, then restored.
- **Shader guard** — while a shader pack is active, only the Y-band strategies pause (the
  baseline sphere keeps working), because shader packs fill the image holes with LODs but usually
  do **not** put LODs into the shadow map.
- **Diagnostics** — per-frame counters for culled / sphere / brute / fog-kept / preloaded
  sections, plus a `notReady` backlog counter that distinguishes "everything is already built"
  from "the preloader cannot keep up".

### Rule syntax

```text
when y>=16 cull y<0
when y<-16 cull y>0
```

The `->` and `:` separators are accepted too (`when y>=16 -> cull y<0`, `when y >= 16 : cull y < 0`).
The band is half-open and a section that straddles the boundary is kept, so the mod never cuts
through the section the camera is standing in. A strategy may also `keep` instead of `cull`, which
protects a band from other rules.

### Compatibility

Each branch of this repository is one release band. Pick the branch that matches your Minecraft
version.

| Branch | Minecraft | NeoForge | Sodium required | Status |
| --- | --- | --- | --- | --- |
| `neoforge-1.21.1` | 1.21 – 1.21.1 | 21.1.x | 0.6.13 **or** 0.8.15 | tested |
| `neoforge-1.21.2-1.21.5` | 1.21.2 – 1.21.5 | 21.2+ | 0.6.x | tested |
| `neoforge-1.21.6-1.21.10` | 1.21.6 – 1.21.10 | 21.6+ | 0.7.x | tested |
| `neoforge-1.21.11` | 1.21.11 | 21.11+ | 0.8.15 | verification pending |

Minecraft 1.21.9 is **not supported**: Sodium has no build for that version, and this mod is a
Sodium addon, so it would load but do nothing.

Why the bands split this way: the deciding factor is the **Sodium generation**, not the Minecraft
layout. Sodium 0.7 kept the old options screen but already moved to the 0.8-style build queue,
and Sodium 0.8 replaced the options screen with the Config API — the two cannot live in one
compile unit. See [`BANDS.md`](BANDS.md) for the full matrix and per-band code differences.

### Requirements

- Minecraft as listed above, NeoForge as listed above, **Java 21**.
- **Sodium** (NeoForge build) — required for any culling to happen. Without it the mod loads but
  changes nothing.
- Optional: **Distant Horizons** 3.3.3+ (3.4.1+ for the newer bands) for the LOD handoff.
- Optional: **Iris** 1.7+ for the shader guard. Only shader packs that support Distant Horizons
  will cover the holes with LODs.

### Installation

1. Install NeoForge for your Minecraft version.
2. Install Sodium.
3. Drop the jar for your band into `.minecraft/mods`.
4. Optional: install Distant Horizons and/or Iris.

Client-side only. A dedicated server never needs this mod; it does not send packets or change
world data.

### Configuration

`config/verticalrenderingculling-client.toml` (NeoForge config screen is also registered).

Key options:

| Option | Default | Meaning |
| --- | --- | --- |
| `enabled` | `true` | Master switch. |
| `defaultSphere.mode` | `NEAREST_POINT` | Baseline ellipsoid mode: `OFF`, `NEAREST_POINT`, `CENTER`. |
| `defaultSphere.verticalScale` | `0.75` | Vertical radius = render distance × this. |
| `bruteForce.enabled` | `false` | Enable the Y-band strategies. |
| `bruteForce.rules` | two examples | One strategy per line, `priority|name|when … cull …`. |
| `preload.enabled` | `true` | Warm sections before a boundary is crossed. |
| `preload.leadDistanceBlocks` | `64` | Start warming this far from the boundary. |
| `preload.strategy` | `BALANCED` | `AGGRESSIVE` / `BALANCED` / `CONSERVATIVE`. |
| `preload.maxSectionsPerFrame` | `32` | Preload budget per client frame. |
| `fogGuard.enabled` / `fogGuard.blocks` | `true` / `32` | Protected outer ring for distance fog. |
| `distantHorizons.lodTakeover.enabled` | `false` | Let DH LODs cover the culled sections. |
| `distantHorizons.lodTakeover.minOverdraw` | `0.05` | Overdraw prevention applied while culling. |
| `shaders.pauseVerticalCulling` | `true` | Pause Y-band strategies while a shader pack is active. |
| `debug.showStats` | `false` | Per-frame counters (F3 and a 10 s log summary). |
| `conflictTieBreaker` | `KEEP_WINS` | `KEEP_WINS` or `CULL_WINS` for equal priorities. |

### Diagnostics

On **1.21.1 – 1.21.5** the F3 screen gets a line when `debug.showStats` is on:

```text
[vrc] culled 286 | sphere 286 | brute 0 | fogKept 0 | preload 0 (radius 3, notReady 0)
```

`preload` counts sections queued this frame; `notReady` counts band sections whose chunk data has
not arrived yet. `preload 0` with `notReady 0` means everything is already built, while
`preload 0` with `notReady > 0` means the preloader is behind — raise
`preload.maxSectionsPerFrame`.

On **1.21.6 and newer** that overlay event no longer exists (NeoForge replaced it with
`RegisterDebugEntriesEvent`); use the 10 s DEBUG log summary instead:

```text
[vrc] frame 7962: culled 286 (sphere 286, brute 0, fogKept 0), preloaded 0
```

Distant Horizons handoff is logged when it flips:

```text
DH LOD takeover on: overdraw prevention -1.0 -> 0.05 while culling
DH LOD takeover off: overdraw prevention restored
```

### Building from source

Requires JDK 21 and a network connection for the first build (NeoForm).

```bash
./gradlew build
```

Reference mod jars are **not** committed. Place them in `libs/` as described in
[`libs/README.md`](libs/README.md) before building. The output jar lands in
`build/libs/verticalrenderingculling-1.0.0.jar`.

### Known limitations

- **Sodium is mandatory.** No Sodium, no culling — the mod is an addon, not a renderer.
- **The shadow map is the weak spot with shaders.** LODs cover the image, but most shader packs
  do not render LODs into the shadow map, so culled terrain stops casting shadows. That is why
  the shader guard pauses the Y-band strategies by default (`shaders.pauseVerticalCulling`).
- **1.21.6+ has no F3 line** (see Diagnostics).
- **Distant Horizons LOD columns are never culled by the rule engine.** The engine judges vanilla
  sections only; the DH integration is the overdraw handoff. Culling LOD columns would need a DH
  culling hook that can express "cull part of a column", which the DH API cannot do.
- **Sections are 16³.** Boundaries are quantised to 16 blocks and the 3×3×3 sections around the
  camera are always kept.

### License

GNU General Public License v3.0 — see [LICENSE](LICENSE).

### Credits

- Author: **youyiMC**
- Built as an addon to [Sodium](https://github.com/CaffeineMC/sodium) and interoperating with
  [Distant Horizons](https://gitlab.com/distant-horizons-team/distant-horizons) and
  [Iris](https://github.com/IrisShaders/Iris).
- The baseline ellipsoid follows the approach popularised by Better Render Distance.

---

## 中文

### 要解决的问题

Minecraft 1.18+ 把世界拉高到 384 格，但渲染距离仍然是**水平圆柱**。站在 Y=320 的玩家依然要为
脚下每一段地下区块付出渲染代价，站在 Y=-50 的玩家依然要为地表付出代价。在大型整合包里，这会
表现为一道很明显的帧时间断崖：同一个地点，Y 低于某个值就掉帧、高于它就立刻恢复，而服务端的 TPS
和 MSPT 完全正常。

VRC 让你能描述**什么时候**剔除某一垂直区间、**剔除哪一段**，而不是只能忍受那个圆柱。

### 功能

- **基线球形剔除**：相机周围的 BRD 式椭球（BRD = Better Render Distance）。默认保守，不写规则也能用。
- **Y 轴策略**：形如 `when y>=16 cull y<0` 的规则，带优先级、剔除/保留两种动作，并有图形编辑器
  （按优先级并列成组、整组上下移动、重命名、删除）。
- **渐进预载**：被 Y 轴规则暂时隐藏的区段会提前排队构建，跨过边界时是"可见性翻转"而不是"构建风暴"。
  窗口长度、策略档位、每帧预算都可配。
- **雾保护**：保留渲染距离最外圈，让原版距离雾还有地形可以过渡。
- **Distant Horizons 接管**：有策略正在剔除时临时压低 DH 的 overdraw prevention，让它的 LOD 画到
  足够近以填补本模组开的洞，剔除结束后恢复原值。
- **光影守卫**：光影包激活时只暂停 Y 轴策略（基线球形照常工作）。原因是 LOD 能补画面上的洞，但
  多数光影包不会把 LOD 画进阴影贴图，照剔的代价会落在阴影上。
- **诊断计数**：每帧统计 culled / sphere / brute / fogKept / preloaded，外加 `notReady` 积压计数，
  用来区分"该建的都建好了"和"预载跟不上"。

### 规则语法

```text
when y>=16 cull y<0
when y<-16 cull y>0
```

也接受 `->` 和 `:` 分隔符。区间是半开的，跨越边界的区段会被保留，所以永远不会切掉相机所在的那一段。
策略还可以用 `keep` 代替 `cull`，把某个区间从其它规则手里保护下来。

### 兼容性

本仓库的每个分支对应一个发布带，按你的 Minecraft 版本选分支。

| 分支 | Minecraft | NeoForge | 需要的 Sodium | 状态 |
| --- | --- | --- | --- | --- |
| `neoforge-1.21.1` | 1.21 – 1.21.1 | 21.1.x | 0.6.13 **或** 0.8.15 | 已实机验证 |
| `neoforge-1.21.2-1.21.5` | 1.21.2 – 1.21.5 | 21.2+ | 0.6.x | 已实机验证 |
| `neoforge-1.21.6-1.21.10` | 1.21.6 – 1.21.10 | 21.6+ | 0.7.x | 已实机验证 |
| `neoforge-1.21.11` | 1.21.11 | 21.11+ | 0.8.15 | 待实机验证 |

**1.21.9 不受支持**：Sodium 没有该版本的构建，而本模组是 Sodium 附属，装上也不会生效。

为什么这样分带：决定因素是 **Sodium 的分代**，不是 MC 的排布。Sodium 0.7 保留了旧设置界面但已经
换用 0.8 的构建队列，Sodium 0.8 又用 Config API 取代了旧设置界面——两者无法共存于一个编译单元。
完整的带矩阵与各带代码差异见 [`BANDS.md`](BANDS.md)。

### 依赖要求

- 上表对应的 Minecraft 与 NeoForge，**Java 21**。
- **Sodium**（NeoForge 版）—— 没有它不会有任何剔除发生；模组会加载但不改变渲染。
- 可选：**Distant Horizons** 3.3.3+（新带需要 3.4.1+）用于 LOD 接管。
- 可选：**Iris** 1.7+ 用于光影守卫。只有为 DH 写过支持的光影包才会用 LOD 补洞。

### 安装

1. 装好对应版本的 NeoForge。
2. 装好 Sodium。
3. 把对应分支的 jar 放进 `.minecraft/mods`。
4. 可选：装 Distant Horizons 和/或 Iris。

纯客户端模组。专用服务器不需要安装，它不发送自定义包、不修改世界数据。

### 配置

`config/verticalrenderingculling-client.toml`（也注册了 NeoForge 的配置界面）。

主要配置项：

| 配置项 | 默认值 | 含义 |
| --- | --- | --- |
| `enabled` | `true` | 总开关。 |
| `defaultSphere.mode` | `NEAREST_POINT` | 基线椭球模式：`OFF` / `NEAREST_POINT` / `CENTER`。 |
| `defaultSphere.verticalScale` | `0.75` | 垂直半径 = 渲染距离 × 该值。 |
| `bruteForce.enabled` | `false` | 启用 Y 轴策略。 |
| `bruteForce.rules` | 两条示例 | 一行一条，格式 `优先级|名字|when … cull …`。 |
| `preload.enabled` | `true` | 跨边界前预热区段。 |
| `preload.leadDistanceBlocks` | `64` | 离边界多远开始预热。 |
| `preload.strategy` | `BALANCED` | `AGGRESSIVE` / `BALANCED` / `CONSERVATIVE`。 |
| `preload.maxSectionsPerFrame` | `32` | 每帧预载预算。 |
| `fogGuard.enabled` / `fogGuard.blocks` | `true` / `32` | 为距离雾保护的最外圈。 |
| `distantHorizons.lodTakeover.enabled` | `false` | 让 DH 的 LOD 顶替被剔除的区段。 |
| `distantHorizons.lodTakeover.minOverdraw` | `0.05` | 剔除期间使用的 overdraw prevention。 |
| `shaders.pauseVerticalCulling` | `true` | 光影激活时暂停 Y 轴策略。 |
| `debug.showStats` | `false` | 每帧计数（F3 与每 10 秒的日志摘要）。 |
| `conflictTieBreaker` | `KEEP_WINS` | 同优先级冲突策略：`KEEP_WINS` 或 `CULL_WINS`。 |

### 诊断读法

**1.21.1 – 1.21.5**：`debug.showStats` 打开后 F3 会多一行：

```text
[vrc] culled 286 | sphere 286 | brute 0 | fogKept 0 | preload 0 (radius 3, notReady 0)
```

`preload` 是本帧入队的区段数，`notReady` 是因区块数据未到而没建成的区段数。`preload 0 + notReady 0`
表示该建的都建好了；`preload 0 + notReady > 0` 才是预载跟不上，这时调高 `preload.maxSectionsPerFrame`。

**1.21.6 及以后**：那个 F3 事件已被 NeoForge 换成 `RegisterDebugEntriesEvent`，本带暂用每 10 秒的日志摘要：

```text
[vrc] frame 7962: culled 286 (sphere 286, brute 0, fogKept 0), preloaded 0
```

Distant Horizons 接管翻转时会打日志：

```text
DH LOD takeover on: overdraw prevention -1.0 -> 0.05 while culling
DH LOD takeover off: overdraw prevention restored
```

### 从源码构建

需要 JDK 21，首次构建需要联网（NeoForm）。

```bash
./gradlew build
```

参考模组 jar **不入库**，构建前按 [`libs/README.md`](libs/README.md) 放进 `libs/`。产物在
`build/libs/verticalrenderingculling-1.0.0.jar`。

### 已知限制

- **Sodium 是硬依赖**。没有 Sodium 就没有剔除——这是附属模组，不是渲染器。
- **光影下最弱的一环是阴影**。LOD 能补画面，但多数光影包不会把 LOD 画进阴影贴图，被剔除的地形会
  失去投影。这也是光影守卫默认暂停 Y 轴策略的原因。
- **1.21.6+ 没有 F3 行**（见上一节）。
- **规则引擎不会剔除 Distant Horizons 的 LOD 列**。引擎只判定原版区段，DH 侧只有 overdraw 接管。
  要按规则剔 LOD 列，需要一个能表达"只剔除某一列的一部分"的 DH 接口，而 DH 目前没有。
- **区段是 16³**。边界按 16 格量化，相机周围 3×3×3 的区段永远保留。

### 许可证

GNU General Public License v3.0 —— 见 [LICENSE](LICENSE)。

### 致谢

- 作者：**youyiMC**
- 作为 [Sodium](https://github.com/CaffeineMC/sodium) 的附属开发，并与
  [Distant Horizons](https://gitlab.com/distant-horizons-team/distant-horizons) 和
  [Iris](https://github.com/IrisShaders/Iris) 互操作。
- 基线椭球沿用 Better Render Distance 推广的做法。
