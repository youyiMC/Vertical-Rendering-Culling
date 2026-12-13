# Sodium 接入笔记（0.6 / 0.7 / 0.8）

参考：
- `libs/sodium-neoforge-0.6.13+mc1.21.1.jar`
- `libs/sodium-neoforge-api-0.8.14-beta.3+mc1.21.1.jar`
- 源码标签：`mc1.21.10-0.7.3`、`mc1.21.11-0.8.14`、`1.21.1/stable`

## 版本分代

| 版本 | 菜单/配置 API | 可见性 hook |
|---|---|---|
| **0.6.x** | 旧 `SodiumGameOptionPages` + `OptionImpl` / `CyclingControl` | `OcclusionCuller.isWithinRenderDistance` |
| **0.7.x** | 仍是旧 `SodiumGameOptionPages` 体系；没有 `ConfigEntryPoint` | 同名私有方法；`findVisible` 的 visitor 类型已变化 |
| **0.8.0+** | 旧 GUI 被移除；改用 `ConfigEntryPoint` / `@ConfigEntryPointForge` / `ConfigBuilder` | 同名私有方法仍在 |

关键结论：

- **0.8 不再有 `SodiumGameOptionPages`**。继续把 0.6 的 Mixin 应用到 0.8 会直接崩。
- **0.8 的 `findVisible` 参数从 `OcclusionCuller.Visitor` 变成 `RenderSectionVisitor`**，但我们注入的是
  `isWithinRenderDistance(CameraTransform, RenderSection, float)`，0.6.13 和 0.8.14 的签名相同，所以
  可见性 hook 可以共用。
- 0.8 的 `CameraTransform` 仍暴露 `x/y/z`（double），`RenderSection` 仍有 `getChunkX/Y/Z()`。
- 0.8 的 API 构件发布在 CaffeineMC Maven：
  `net.caffeinemc:sodium-neoforge-api:0.8.14-beta.3+mc1.21.1`（另有 0.8.12/0.8.13 的 1.21.1 构件）。

## 自动检测

`SodiumCompat.detect()` 只查类路径资源，不加载 Sodium 类：

```text
有 net/caffeinemc/mods/sodium/api/config/ConfigEntryPoint.class  -> MODERN_08
否则有 net/caffeinemc/mods/sodium/client/gui/SodiumGameOptionPages.class -> LEGACY_06_07
否则 -> NONE
```

`VrcMixinPlugin` 根据结果决定：

- `SodiumGameOptionPagesMixin` 只在 `LEGACY_06_07` 应用；
- `SodiumOcclusionCullerMixin` 在 `LEGACY_06_07` 和 `MODERN_08` 都应用；
- 旧菜单 Mixin 加了 `@Pseudo`，0.8 上目标类不存在时也不会因目标缺失直接炸。

## 0.8 菜单入口

```java
@ConfigEntryPointForge("verticalrenderingculling")
public final class Sodium08ConfigEntryPoint implements ConfigEntryPoint {
    @Override
    public void registerConfigLate(ConfigBuilder builder) {
        // builder.createOptionPage()
        // builder.createOptionGroup()
        // builder.createEnumOption(id, SphereMode.class)
        // .setElementNameProvider(...)
        // .setBinding(Config::setSphereMode, Config::sphereMode)
        // .setStorageHandler(Config::saveSphereMode)
        // .setFlags(OptionFlag.REQUIRES_RENDERER_UPDATE)
    }
}
```

0.8 的 `ConfigEntryPoint` 由 Sodium 的 NeoForge 注解扫描器加载；0.6/0.7 没有这个注解，
所以这个类不会被触碰。

## 0.6 / 0.7 菜单入口

旧版没有公开的“添加选项”API，只能重建 `SodiumGameOptionPages.performance()` 返回的
`OptionPage`，追加 `OptionGroup`。这部分继续使用 `SodiumOptionsIntegration` +
`CyclingControl`。

## 关键签名（0.6.13 / 0.8.14 共性）

```java
public class net.caffeinemc.mods.sodium.client.render.chunk.occlusion.OcclusionCuller {
    private static boolean isWithinRenderDistance(CameraTransform camera,
                                                  RenderSection section,
                                                  float maxDistance);
}
```

`isWithinRenderDistance` 的原版逻辑是圆柱：

```java
dx = nearestToZero(originX - camera.intX, originX + 16 - camera.intX) - camera.fracX;
dy = nearestToZero(originY - camera.intY, originY + 16 - camera.intY) - camera.fracY;
dz = nearestToZero(originZ - camera.intZ, originZ + 16 - camera.intZ) - camera.fracZ;
return dx*dx + dz*dz < maxDistance*maxDistance && abs(dy) < maxDistance;
```

注意：

- 只在规则返回 `CULL` 时取消；返回 `PASS` 时让 Sodium 的圆柱判定继续。
- `maxDistance` 是方块单位，用它反推渲染距离比读视频设置更贴近当前帧。
- 该方法是 `private static`，Mixin handler 也必须是 `static`。
- `@Mixin(..., remap = false)`，Sodium 的类不在 Mojang 映射里。

## 配置刷新

0.6/0.7 用 `OptionFlag.REQUIRES_RENDERER_UPDATE`；0.8 用 API 的
`OptionFlag.REQUIRES_RENDERER_UPDATE`。两者都会触发 Sodium 的可见性刷新。

## 条件加载

Sodium 是可选依赖。Mixin 配置需要 `IMixinConfigPlugin`：

- `shouldApplyMixin` 只在对应 Sodium 分代存在时返回 true。
- 不要把旧 GUI Mixin 无条件应用到 0.8，否则目标类不存在会崩。
- 0.8 的 `ConfigEntryPoint` 类不要被 0.6/0.7 加载；它只在 0.8 的注解扫描器中被实例化。

## 与 Embeddium 的差异

Embeddium 是 Forge 侧的 Sodium 分支，包名通常是 `org.embeddedt.embeddium...`，类结构相近但
不保证二进制兼容。Stage 5 再单独适配；当前只保证 Sodium 0.6/0.7/0.8。

