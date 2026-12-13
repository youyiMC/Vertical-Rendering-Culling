# NeoForge 1.21.x 分支带（构建与验证状态）

一个仓库、四条带、每条带一个 jar。带的划分依据是 **Sodium 的分代**，不是 MC 的排布——
详见 `verticalrenderingculling-neoforge-1.21.1/docs/MULTIVERSION.md`。

| 分支带 | 目录 | MC | NeoForge 基准 | Sodium | jar | 测试 | 实机验证 |
| --- | --- | --- | --- | --- | --- | --- | --- |
| `neoforge-1.21.1` | `verticalrenderingculling-neoforge-1.21.1` | 1.21 – 1.21.1 | 21.1.268 | 0.6.13 或 0.8.15 | 132,768 B | 102/102 | ✅ 已验（含 0.6.13 / 0.8.15 / BSL 光影） |
| `neoforge-1.21.2-1.21.5` | `verticalrenderingculling-neoforge-1.21.2-1.21.5` | 1.21.2 – 1.21.5 | 21.5.101 | 0.6.x | 125,014 B | 102/102 | ✅ 人工验证通过（2026-12-13） |
| `neoforge-1.21.6-1.21.10` | `verticalrenderingculling-neoforge-1.21.6-1.21.10` | 1.21.6 – 1.21.10 | 21.10.64 | 0.7.x | 124,568 B | 103/103 | ✅ 人工验证通过（2026-12-13） |
| `neoforge-1.21.11` | `verticalrenderingculling-neoforge-1.21.11` | 1.21.11 | 21.11.48 | 0.8.15 | 119,436 B | 99/99 | ⏳ 待实机（2026-12-13 出包） |

jar 位置为 `<目录>/build-vrc/libs/`，文件名带加载器与 MC 带后缀（`gradle.properties` 的
`dist_suffix` + `build.gradle` 的 `version` 拼出来）：

```text
verticalrenderingculling-1.0.0-mc1.21.1-neoforge.jar
verticalrenderingculling-1.0.0-mc1.21.2-1.21.5-neoforge.jar
verticalrenderingculling-1.0.0-mc1.21.6-1.21.10-neoforge.jar
verticalrenderingculling-1.0.0-mc1.21.11-neoforge.jar
```

发布用的四个包已集中到工作区 `dist/`。

## 每条带的元数据

```text
1.21.1        : minecraft [1.21,1.21.2)     neoforge [21.1,)
1.21.2-1.21.5 : minecraft [1.21.2,1.21.6)   neoforge [21.2,)
1.21.6-1.21.10: minecraft [1.21.6,1.21.11)  neoforge [21.6,)
1.21.11       : minecraft [1.21.11,1.22)    neoforge [21.11,)
```

## 为什么不是三条带

- **1.21.9 不可用**：Sodium 没有任何 1.21.9 构建，而本模组是 Sodium 附属，装了也不生效。
- **1.21.11 必须单独一条**：0.7 与 0.8 的分界不在队列 API（两者都是 `TaskQueueType`），而在设置
  界面（0.7 = `SodiumGameOptionPages`，0.8 = `ConfigEntryPoint`）；两套 mixin 的目标类在对方 jar
  里不存在，一个编译单元装不下。

## 各带与 1.21.1 的代码差异

1. **区块边界**：1.21.2 起 `getMinSection→getMinSectionY`、`getMaxSection→getMaxSectionY`，且最大值
   变为闭区间端点（比旧版小 1）。涉及 `SodiumPreloadSupport` 与队列适配器。
2. **Sodium 注入点**：1.21.5 起 `update(...)` 多出 `FogParameters` 参数，处理器的签名因此只捕获
   `CallbackInfo`（Mixin 允许只取参数前缀），一套代码跨全部版本。
3. **GUI 事件**：1.21.6 起点击事件变为 `MouseButtonEvent`，列表项绘制从
   `render(GuiGraphics,int,int,int,int,int,int,int,boolean,float)` 换成
   `renderContent(GuiGraphics,int,int,int,boolean,float)`；1.21.6+ 两带已适配。
4. **F3 读数**：1.21.6 删除了 `CustomizeGuiOverlayEvent.DebugText`，改用
   `RegisterDebugEntriesEvent` + `DebugScreenEntry`。**1.21.6+ 两带当前没有 F3 行**，靠
   `debug.showStats=true` 时日志里每 10 秒的 `[vrc] frame N: culled …` 观测；F3 新 API 待补。
5. **适配器选择**：改为按队列词汇的类存在性判定（`TaskQueueType` / `ChunkUpdateType`），
   因为 Sodium 0.7 是「旧界面 + 新队列」的混合体，按界面分代会让两个队列适配器都不装、预载静默失效。
6. **1.21.11 额外改名**：`net.minecraft.resources.ResourceLocation` → `Identifier`；
   `Camera#getPosition()` → `position()`。1.21.11 带因此**没有旧界面代码**，设置入口只剩
   Sodium 0.8 的 `ConfigEntryPoint` 页面。

## 构建配方（代理/断流环境）

```powershell
# 在任意一条带目录下
gradlew.bat build --no-daemon --console=plain --max-workers=1 -PvrcBuildDir=build-vrc `
  -I C:/Users/youyi/Documents/Mods_development/verticalrenderingculling/.tmp/local-mirror.gradle
```

各带 `gradle.properties` 已固化：`org.gradle.java.home` 指向 JDK 21（JDK 17 握手直接 EOF）、
TLS1.2、DNS TTL=0、仓库重试 5 次、`neoForge.neoFormRuntime.useEclipseCompiler=false`
（1.21.5+ 用 ECJ 会在 `MobSpawnSettings.java` 报 `Pb(70)`）。

代理是 TUN + fake-IP，**不要**配 Gradle 的 proxy 属性；大文件（MC client/server、`jst-cli-bundle`）
用分块 Range 下载预灌缓存：`~/.gradle/caches/neoformruntime/artifacts/minecraft_<ver>_{client,server}.jar`。
