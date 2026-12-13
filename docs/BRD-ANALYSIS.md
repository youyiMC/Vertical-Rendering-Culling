# Better Render Distance 反编译分析

参考 jar：`BetterRenderDistance-1.2.2+mc1.21.11.jar`（Fabric，闭源）。使用 CFR 0.152 反编译，
仅用于理解算法与接入点，不复制其代码。

## 关键类

| 类 | 作用 |
|---|---|
| `BRDCullMath` | 椭球数学：水平半径、垂直半径、最近点判定 |
| `SodiumOcclusionCullerMixin` | Sodium 路径：在 `findVisible` 头部缓存半径，在 `isWithinRenderDistance` 中做椭球判定 |
| `LevelRendererCullMixin` | 无 Sodium 时的回退：过滤 `LevelRenderer` 的可见 section 列表 |
| `BRDConfig` | JSON 配置 + 自动垂直缩放预设 |
| `BRDDistantHorizonsCompat` | 只调整 DH 的 `overdrawPreventionRadius`，不是真正的垂直剔除 |
| `BetterRenderDistanceMixinPlugin` | 按 Sodium/Physics Mod 是否存在决定是否应用 Mixin |

## 球体公式（Sodium 路径）

水平半径：

```text
radiusChunksH = max(renderDistance + 0.25, 2.0)
radiusBlocksH = radiusChunksH * 16
```

垂直半径：

```text
radiusChunksV = max(round(renderDistance * verticalScale), 1)
radiusBlocksV = (radiusChunksV + 0.5) * 16
```

判定：

```text
dx = sectionCenterX - cameraX
dz = sectionCenterZ - cameraZ
d2xz = dx*dx + dz*dz

dy = nearestToZero(sectionOriginY - cameraY - 1,
                   sectionOriginY - cameraY + 17)

norm = d2xz / radiusBlocksH^2 + dy^2 / radiusBlocksV^2
cull if norm > 1
```

注意：BRD 用的是**区段中心**的水平距离 + 区段 Y 范围到相机的最近距离；本项目的
`SphereCullRule` 用区段包围盒的最近点，视觉上更保守，不会因为中心点在球外而切掉仍可见的角。

## 中心点 vs 最近点

BRD 的 Sodium 路径是“水平区段中心 + 垂直最近点”：

- 水平：`section.getChunkX() << 4 + 8`、`getChunkZ() << 4 + 8`
- 垂直：区段 Y 范围到相机的最近值

它不是纯 3D 中心，所以垂直方向是精确的，水平方向是近似的。区段水平中心在球外、
但角仍在球内时，BRD 会剔除这个区段；0.25 chunk 的 padding 只能缓解。

本项目的 `SphereCullRule.SectionTest` 提供两种模式：

- `NEAREST_POINT`：把相机 clamp 到区段 AABB，判断 AABB 与椭球是否相交；不会漏掉可见角。
- `CENTER`：BRD 风格，水平中心 + 垂直最近点；剔得更激进，边缘可能缺块。

Sodium 性能页把这两种模式与 `OFF` 做成了一个三态循环按钮
（`球形剔除：关 / 区段最近点 / 区段中心点`）。

## 重要结论

1. **BRD 没有暴力 Y 轴剔除**：它只有“球体/椭球”一种形状，不能表达“Y=16 时剔除 Y<0”。
2. **BRD 没有渐进预载**：半径变化或跨越边界时，Sodium 直接重建可见列表，容易产生瞬时卡顿。
3. **BRD 的 DH 兼容不是垂直剔除**：它只是把 DH 的 overdraw 半径调小，避免 LOD 与原生区块重叠；
   远处 LOD 的垂直方向仍然存在。
4. **BRD 是 Fabric-only**：配置用 FabricLoader，事件用 Fabric API；NeoForge 版不能直接复用。
5. **BRD 的 Mixin 目标随 Sodium 版本变化**：1.21.11 的 Sodium 使用
   `OcclusionCuller.findVisible(RenderSectionVisitor, ...)`；1.21.1 的 Sodium 0.6.13 使用
   `OcclusionCuller.findVisible(OcclusionCuller.Visitor, ...)`，接入时要按实际版本校准。

## 对本项目的直接启示

- 保留 BRD 的椭球作为默认规则，但把判定改成可组合的 `CullingRule`。
- 暴力剔除必须单独建模为 `VerticalBandCullRule`，并明确“跨界区段保留”。
- 预载必须在可见性切换前完成网格构建，否则仍会抽帧。
- DH 需要单独的 `DH_LOD` 目标和水平保护规则，不能复用 BRD 的 overdraw 方案。
- Mixin 必须做版本/模组存在性检查，Sodium 与 Embeddium 分开适配。
