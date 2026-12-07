# Dynamic Player Hitboxes

Minecraft Java 1.20.1 · Forge 47.4.26 · Java 17

客户端和服务端都需要安装相同版本的 `dhb-2.0.jar`，以及 Kotlin for Forge 4.12.0。用新 JAR 替换各自 `mods` 目录中的旧版，然后重启。Forge 握手会拒绝缺少 DHB 或 DHB 版本不同的连接。

## 命中判定

头、躯干、双臂和双腿各使用一个有向包围盒（OBB）。近战准星选取和原版投射物沿实际射线取最近的交点；服务端对玩家间的直接近战重新检查距离、方块遮挡和目标。范围伤害仍按原版处理。移动、推挤、玩家之间的物理碰撞均保持原版。

按 `F3+B`，从第三人称或另一名玩家身上查看六个白色线框。眼高和视线仍用原版指示。线框使用命中判定的 Tick 姿态，快速运动时可能与渲染帧插值后的皮肤稍有差异。

原生 Tick 驱动姿态。新追踪玩家时，服务端发送步态相位和速度；持续移动时每 80 Tick 最多校准一次。双端本地重建部位盒，不逐 Tick 传输骨骼矩阵。

## 模组兼容

- TaCZ 为可选依赖。适配目标为 `1.1.8-hotfix2`，按最先击中的部位区分头部与身体，穿透和伤害由 TaCZ 处理。
- TaCZ Tweaks `2.14.2` 的子弹检测调用同一 TaCZ 入口。
- 使用原版 `ProjectileUtil` 相应重载的模组可共享判定。独立射线算法和第三方骨骼动画不会自动适配。

## 延迟补偿

首次启动服务端（含单人世界）会生成 `config/dhb-lag-compensation.json`。以下为默认值。联机时以服务端配置为准；修改后重启游戏或独立服务端。

```json
{
  "mode": "tacz",
  "maxHistoryTicks": 6,
  "fullCompensationPingMs": 300,
  "predictOneTick": false
}
```

- `tacz`：沿用 TaCZ 的位置修正及其配置，用当前姿态判断部位。`native`：DHB 独立处理 TaCZ 子弹的玩家命中，使用当时世界位置与当时六个部位的姿态。两种模式不叠加。原版近战和箭矢仍只使用当前姿态。
- `maxHistoryTicks`：每个目标最多开放的**额外历史帧**，范围 `0–120`。当前帧始终有效，不占历史上限。
- `fullCompensationPingMs`：射手达到最大补偿所需的 Ping，必须为正整数。开放数量为 `floor(maxHistoryTicks × min(射手 Ping / fullCompensationPingMs, 1))`，实际数量还受已保存历史限制。默认 `0 / 150 / 300 ms` 分别开放 `0 / 3 / 6` 个历史帧，与目标的 Ping 无关。
- `predictOneTick`：开启后，由最近两个连续 Tick 的位置、部位中心和旋转额外推算一个未来帧，不占历史上限。预测只算一步，不把预测结果写回历史。`6` 个历史帧加上当前和预测帧，最多同时检测 `8` 帧。

同一发子弹穿过某个玩家的多个快照，只保留沿弹道最近的一次部位命中。不同目标仍可被穿透。F3+B 继续显示当前姿态；历史窗口按射手单独计算。

## 构建

在此目录执行 `./gradlew build`（Windows：`gradlew.bat build`）。本机也可运行 `powershell -ExecutionPolicy Bypass -File .\build.ps1`，优先使用已有的 Gradle 缓存和模组依赖。产物位于 `build/libs/dhb-2.0.jar`。

仓库中的 `release/dhb-2.0.jar` 是与该提交同源的预构建产物，可直接放入客户端与服务端的 `mods` 目录。

本机的 Forge 集成测试入口为 `python src/test/java/dev/dhb/integration/run.py`。无参数时不加载 TaCZ。使用 `--tacz` 测试 TaCZ 补偿模式，使用 `--native` 测试 DHB 原生补偿模式。两个模式均加载本地 TaCZ、TaCZ Tweaks 和对应依赖。测试在临时目录中创建世界。
