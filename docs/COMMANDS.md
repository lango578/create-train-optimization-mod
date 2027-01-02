# 命令详解（v2.2.0）

根命令：`/createtrain_opt`，完整等价别名：`/ctopt`。

- 权限等级 `0`（所有玩家可用）：`status`、`bench`
- 权限等级 `2`（OP / 单人主机）：`reload`、`hud`、`set`、`throttle`、`items`、`fluid`、`goal`、`be`

## 子命令一览

| 子命令 | 参数 | 权限 | 说明 |
| --- | --- | --- | --- |
| `/ctopt status` | 无 | 0 | 输出当前堆内存、各项优化开关与运行时真实计数器；客户端额外输出 FPS / 1% Low / 0.1% Low / p95 / MSPT / GC |
| `/ctopt bench` | 无 | 0 | 仅客户端：刷新帧时间窗口并导出基准 JSON（默认 `logs/createtrain_bench.json`，或 `-Dcreatetrain.bench.out=<path>` 指定路径） |
| `/ctopt reload` | 无 | 2 | 重新加载 `createtrain_optimization.toml` 并即时刷新 `EntityThrottleHandler` 参数 |
| `/ctopt hud toggle <bool>` | `true/false` | 2 | 开关 HUD 并写盘 |
| `/ctopt hud gpu <bool>` | `true/false` | 2 | 开关异步显卡/显存监控并写盘 |
| `/ctopt hud position <pos>` | `top_left\|top_right\|bottom_left\|bottom_right` | 2 | 设置 HUD 停靠位置并写盘 |
| `/ctopt hud offset <x> <y>` | `0–1000` `0–1000` | 2 | 设置 HUD 边距偏移并写盘 |
| `/ctopt set strutCmeFix <bool>` | `true/false` | 2 | 开关 Struts CME 防崩溃修复 |
| `/ctopt set particleGuard <bool>` | `true/false` | 2 | 开关自适应粒子突发限流 |
| `/ctopt set particleSoftCap <cap>` | `500–12000` | 2 | 调整粒子软上限（硬上限自动不低于 `max(cap+1500, 4500)`） |
| `/ctopt set shadowCull <bool>` | `true/false` | 2 | 开关远距实体平面阴影剔除 |
| `/ctopt set shadowDistance <blocks>` | `8–96` | 2 | 调整阴影剔除距离（格） |
| `/ctopt set particleCullDistance <blocks>` | `12–128` | 2 | 爆发粒子剔除半径（软上限之外仅裁此距离以外的粒子） |
| `/ctopt set memoryWarn <true\|false>` | 布尔 | 2 | 堆内存压力预警开关 |
| `/ctopt set memoryPercent <n>` | `60–98` | 2 | 内存预警阈值百分比 |
| `/ctopt throttle status` | 无 | 2 | 查看 Opt-1 实体节流参数与累计取消 tick 数 |
| `/ctopt throttle on\|off` | 无 | 2 | 开启/关闭远距实体节流（即时生效并写盘） |
| `/ctopt throttle skip <n>` | `2–20` | 2 | 设置相位放行间隔（每 `n` 刻放行 1 刻） |
| `/ctopt throttle distance <blocks>` | `0–512` | 2 | 设置玩家保护距离（`0` = 不限距离） |
| `/ctopt throttle blacklist <csv>` | 逗号分隔命名空间 | 2 | 覆盖黑名单命名空间列表 |
| `/ctopt items on\|off` | 无 | 2 | 开启/关闭 Opt-2 远距物品实体节流 |
| `/ctopt fluid status` | 无 | 2 | 查看 Opt-2 流体降频参数与累计跳过次数 |
| `/ctopt fluid on\|off` | 无 | 2 | 开启/关闭 Opt-2 远距流体降频 |
| `/ctopt fluid interval <n>` | `2–8` | 2 | 设置流体更新相位周期（默认 `3`） |
| `/ctopt fluid distance <blocks>` | `0–512` | 2 | 设置流体降频玩家保护距离（`0` = 不限距离） |
| `/ctopt goal status` | 无 | 2 | 查看 Opt-2b 决策降频参数与累计跳过决策刻 |
| `/ctopt goal on\|off` | 无 | 2 | 开启/关闭 Opt-2b（写盘+立即生效） |
| `/ctopt goal skip <n>` | `2–8` | 2 | 决策相位周期（默认 `3`，须与 skip_factor 互素） |
| `/ctopt be status` | 无 | 2 | 查看 Opt-3 方块实体节流参数、mixin 活性与累计跳过次数 |
| `/ctopt be on\|off` | 无 | 2 | 开启/关闭 Opt-3（实验特性：实测视觉轴 BE 成本极低，默认关；超大工厂可手动启用） |
| `/ctopt be skip <n>` | `2–10` | 2 | BE 降频相位周期（默认 `2`） |
| `/ctopt be distance <blocks>` | `0–512`（0=不限） | 2 | BE 降频生效的玩家距离阈值（默认 `48`） |
| `/ctopt be whitelist <csv>` | 完整类 FQN，逗号分隔 | 2 | 精确匹配白名单；加工类 BE 不得加入 |
| `/ctopt freeze status` | 无 | 2 | 查看 Opt-4 区域冻结总开关、区域清单（序号/维度/区块范围/面积）与两类累计冻结 tick 数 |
| `/ctopt freeze on\|off` | 无 | 2 | 解冻/激活全部区域（圈选记录保留） |
| `/ctopt freeze here <半径>` | `1–32`（区块） | 2 | 以执行玩家所在区块为中心冻结正方形区域（需玩家执行；控制台用 rect） |
| `/ctopt freeze rect <x1> <z1> <x2> <z2>` | 方块坐标，自动规整对角 | 2 | 冻结指定矩形（当前维度）；上限 16 区 |
| `/ctopt freeze remove <序号>` | `1–16` | 2 | 按 status 列表序号移除并解冻 |
| `/ctopt freeze clear` | 无 | 2 | 清空全部区域（全部解冻） |
