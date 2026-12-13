# 策略编辑器（Stage 6）

## 目标

把"往配置里手写 `when y>=16 cull y<0`"换成图形界面，并且让**优先级**成为可拖动的第一等
概念——包括把基础球形剔除排进同一个优先级序列里。

## 入口

Sodium 0.8 的模组选项页（`Vertical Rendering Culling`）新增两项：

| 选项 | 类型 | 行为 |
|---|---|---|
| `Y 轴暴力剔除` | 布尔 | 写入 `bruteForce.enabled`，带 `REQUIRES_RENDERER_UPDATE` 立即生效 |
| `剔除策略优先级配置…` | 外部按钮 | `createExternalButtonOption(...).setScreenConsumer(...)` 打开策略管理界面 |

### 0.6/0.7 的兼容入口

旧菜单没有"外部按钮"这种控件，所以做了两件事（`SodiumGameOptionPagesMixin` 在
`performance()` 的 RETURN 处追加一个 `OptionGroup`，由 `VrcMixinPlugin` 只在检测到
`LEGACY_06_07` 时应用，0.8 上完全不装载）：

| 选项 | 实现 |
|---|---|
| `Y 轴暴力剔除` | 原生 `TickBoxControl`，绑定 `Config::setBruteForceEnabled` / `Config::bruteForceEnabled` |
| `剔除策略优先级配置…` | 自定义 `Control<Boolean>`：`OpenStrategyScreenControl` 在行的数值区绘制一个按钮，点击打开**同一个** `StrategyListScreen` |

要点：

- 旧 GUI 的每个控件都必须带一个值，所以按钮行携带一个从不读写的哑元 `Boolean`；
- 这个哑元有自己的 `OptionStorage`（`getData()` 恒为 `false`），否则 Sodium 会认为该行"已修改"，
  标签会变成斜体并带 `*`；
- `OpenStrategyScreenControl` 引用的是 0.6 的 `Control`/`ControlElement`/`Dim2i`，因此它只被
  旧菜单那条路径加载，0.8 上不会触碰。

> 策略管理界面本身不引用任何 Sodium 类型，两个分代打开的是同一个屏幕。

## 数据模型

一条策略 = **触发条件 + 动作 + 目标区间**，外加名字与优先级。

```text
when y>=16 cull y<0        trigger {>= 16}, CULL, target {< 0}
when y<-16 keep y>0        trigger {< -16}, KEEP, target {> 0}
```

- 触发条件在玩家 Y 上求值；不满足时策略整条不参与。
- 动作二选一：`剔除` / `不要剔除`（KEEP 的 kind 是 `PROTECT`，因此不会被雾保护再豁免一次）。
- 目标区间的比较符支持 `<` `<=` `=` `>=` `>`；`y=64` 表示**包含 64 的那 16 格区段**，
  因为区段是渲染能剔除的最小单位。
- 边界语义沿用 Stage 1：跨越区间的区段保留（`y<0` 不会切掉含 0 的那段）。

存储格式（`bruteForce.rules` 的每一行）：

```text
优先级|名字|when y>=16 cull y<0
```

以 `when` 开头的行仍是旧格式，用 `bruteForce.priority` 作为优先级、名字为空——旧配置
不需要迁移，第一次在 GUI 里保存时才会被改写成新格式。

## 优先级与并列

- 列表按优先级降序；**同优先级的策略并列成一组**，在界面上横向并排显示。
- 上下箭头移动的是**整组**：与相邻组交换优先级数值。这样拖动永远不会把并列关系拆散，
  也不会凭空产生新的优先级数值。
- 球形剔除作为"组员"出现在同一序列中，不可编辑，但它的箭头同样与相邻组交换优先级，
  写回 `defaultSphere.priority`。

## 交互

| 操作 | 结果 |
|---|---|
| 左键策略 | 打开编辑页（名称 / 触发比较符 + 数值 / 剔除或不要剔除 / 目标比较符 + 数值） |
| 右键策略 | 打开重命名页，那里同时有"删除" |
| 行右侧上/下半区 | 整组上移 / 下移 |
| 左下"新建策略" | 新策略落在最低优先级（比现有最低值再低一档），随后进入编辑页 |
| 右下"完成" | 返回 Sodium 选项页 |

数值在保存时夹到 **-64~320**，非数字输入回落到默认值，避免一条手滑把整屏剔除掉。

`Y 轴暴力剔除` 关闭时：界面照常可编辑可保存，顶部会提示"策略已保存但不会生效"，
`Config.reload()` 不把任何策略装进规则集。

## 实现要点

- `culling/strategy/StrategySpec` — 解析/序列化/区间换算，纯逻辑。
- `culling/strategy/StrategyList` — 排序、并列分组、增删改名。
- `culling/strategy/StrategyLayout` — 把球形剔除并入行列表，并提供整组交换。
- `client/gui/StrategyListScreen` / `StrategyEditScreen` / `RenameStrategyScreen` — 不引用任何
  Sodium 类型，因此两个分代都能用。
- `Config.saveLayout(list, spherePriority)` — 列表与球形优先级**一次写入、一次 reload**，
  避免出现半应用的中间状态。

81 个新老单测覆盖了上述纯逻辑（`StrategySpecTest` / `StrategyListTest` / `StrategyLayoutTest`
以及扩展后的 `RuleParserTest`）。

## 遗留

1. **旧菜单入口未实机验证**：0.6/0.7 的按钮行是自定义 `Control` 画的，渲染位置与点击区域
   需要在装有 Sodium 0.6/0.7 的实例里过一遍（当前开发实例是 0.8.13）。
2. ~~GUI 尚未实机验证~~ **2026-12-12 实机确认功能正常**（Sodium 0.8.15）：列表渲染、编辑、
   保存均可用，配置被界面改写成新格式（`0||when y>=16 cull y<0`），即 `Config.saveLayout`
   这条写入路径跑通了。整组拖动优先级仍未单独验过。
3. 目前没有"复制策略"和导入/导出；要批量调整仍可手改配置文件。
