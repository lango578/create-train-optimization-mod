# 配置详解（`createtrain_optimization.toml` — v2.2.0）

路径：`<游戏目录>/config/createtrain_optimization.toml`。

## 1. 格式与安全性

- 逐行 `key = value` 格式，支持 `#` 行注释与行尾注释，值两侧的双引号自动剥离。
- 布尔值支持 `true/1/yes/on` 与 `false/0/no/off`（忽略大小写），无法识别时打 WARN 并保留原值。
- 逐行容错：单行损坏只记录告警并跳过，不导致整个配置重置。
- 原子写盘：先写入 `createtrain_optimization.toml.tmp`，再使用 `ATOMIC_MOVE` 替换（不支持时回退普通替换）。
- 并发安全：全部配置字段均为 `volatile`，读写共用 `ModConfig.LOCK`。
- 兼容升级：旧键 `enable_memory_guard` 仍可被读取并映射到 `show_memory_warning`；已废弃的 v1.x 键会被静默忽略。

## 2. 持久化键全表

| 键 | 类型 | 默认值 | 合法范围 | 说明 |
| --- | --- | --- | --- | --- |
| `enable_strut_cme_fix` | 布尔 | `true` | true/false | Struts `StrutBlockEntity.tick` 防 `ConcurrentModificationException` 快照迭代修复 |
| `enable_particle_burst_guard` | 布尔 | `true` | true/false | 距离感知自适应粒子突发限流（近处战斗/机械粒子完整保留） |
| `particle_soft_cap` | 整数 | `2500` | 500–12000 | 粒子软上限，低于此值完全不干预 |
| `particle_hard_cap` | 整数 | `4500` | `soft+500`–16000 | 粒子硬上限 |
| `particle_cull_distance` | 浮点 | `28.0` | 12.0–128.0 | 软上限以上优先剔除超过该距离的新粒子（格） |
| `enable_far_shadow_cull` | 布尔 | `true` | true/false | 远距实体平面阴影剔除（不剔除玩家阴影） |
| `shadow_cull_distance` | 浮点 | `32.0` | 8.0–96.0 | 阴影剔除距离（格） |
| `show_memory_warning` | 布尔 | `true` | true/false | JVM 堆内存达到告警阈值时在 HUD 显示 `[高压力]` |
| `memory_warn_percent` | 整数 | `88` | 60–98 | 堆内存高压力告警百分比 |
| `entity_throttle_enabled` | 布尔 | `true` | true/false | **Opt-1** 远距被动实体 AI 节流总开关（纯 NeoForge `EntityTickEvent.Pre`） |
| `entity_throttle_skip_factor` | 整数 | `4` | 2–20 | 每 `N` 刻仅放行 `(gameTime + entityId) % N == 0` 那 1 刻，其余 `N-1` 刻跳过 |
| `entity_throttle_distance` | 整数 | `48` | 0–512 | 距本维度最近玩家超过该距离（格）才节流；`0` = 不限距离 |
| `entity_throttle_blacklist` | 字符串 | `create,railways,sable,aeronautics,tacz,touhou_little_maid,ars_nouveau,alexscaves,alexsmobs,cataclysm,dmr,supplementaries,waystones,computercraft,superbwarfare,immersive_aircraft,swem` | 逗号分隔 modId | 黑名单命名空间的实体永不节流/流体降频；另硬编码豁免玩家、投射物、Boss、船/矿车、骑乘、命名/发光实体 |
| `throttle_items_enabled` | 布尔 | `true` | true/false | **Opt-2** 远距 `ItemEntity` 纳入事件节流（副作用：远距掉落物 Age 约慢 `×skip_factor`，近处拾取不受影响） |
| `fluid_throttle_enabled` | 布尔 | `true` | true/false | **Opt-2** 远距流体状态更新降频开关（`EntityFluidThrottleMixin`，仅服务端） |
| `fluid_throttle_interval` | 整数 | `3` | 2–8 | 流体更新相位周期（默认 `3` 与 `skip_factor=4` 互素，避免相位同余） |
| `fluid_throttle_distance` | 整数 | `32` | 0–512 | 距最近玩家超过该距离（格）才降频；`0` = 不限距离 |
| `be_throttle_enabled` | 布尔 | `false`（实验特性，默认关） | true/false | **Opt-3 远距纯视觉方块实体 tick 降频**开关（SmartBlockEntityTicker 门卫，精确类名白名单，加工类 BE 结构上不可能命中） |
| `be_throttle_skip` | 整数 | `2` | 2–10（越界钳制） | BE 降频相位：`(gameTime + pos.asLong()) % N == 0` 那刻正常 tick，其余刻对白名单 BE 跳过整刻 |
| `be_throttle_distance` | 整数 | `48` | 0–512；**0/负=不限距离（最激进）** | 仅当方块到本维度最近玩家距离 > 阈值才降频 |
| `be_throttle_whitelist` | 字符串 | 5 个 Create 类 FQN | 逗号分隔类名 | 精确匹配（非前缀/非继承）；清空后等效关闭；示例：`com.simibubi.create.content.kinetics.simpleRelays.SimpleKineticBlockEntity` |
| `goal_throttle_enabled` | 布尔 | `true` | true/false | **Opt-2b 远距 Mob 决策二级降频**：在 Opt-1 放行刻内部再按相位跳过 `Mob.serverAiStep`（目标选择器/村民工作 AI 等）与 `LivingEntity.pushEntities`（推挤扫描）。移动不受影响；Boss/Warden/骑乘/命名/发光/黑名单/近场豁免；距离与名单与实体节流共享 |
| `goal_throttle_skip` | 整数 | `3` | 2–8（越界钳制） | 决策相位 N：`(gameTime + entityId) % N == 0` 的刻执行 AI 决策。**默认 3 与 skipFactor=4 互素**（若同为 2 的幂会与 Opt-1 放行刻同余空转，教训同 fluid interval） |
| `freeze_enabled` | 布尔 | `true` | true/false | **Opt-4 区域冻结总开关**（默认开但空区域列表=零开销；关=全部解冻且保留圈选记录） |
| `freeze_areas` | 字符串 | `""` | `维度ID;x1;z1;x2;z2` 逗号分隔 | 冻结区域持久化值（**方块角点坐标**，自动规整对角）；由 `/ctopt freeze` 命令维护，维度 ID 含冒号故字段用分号分隔；上限 16 区 |
| `enable_hud` | 布尔 | `true` | true/false | 性能监控 HUD 总开关 |
| `hud_position` | 字符串 | `"top_left"` | `top_left`/`top_right`/`bottom_left`/`bottom_right` | HUD 停靠角落 |
| `hud_x_offset` / `hud_y_offset` | 整数 | `10` / `10` | 0–1000 | HUD 边距偏移（像素） |
| `show_fps` | 布尔 | `true` | true/false | 显示实时 FPS、均值、1% Low 与单人服务端 MSPT |
| `show_cpu` | 布尔 | `true` | true/false | 显示整机与 MC 进程 CPU 占用 |
| `show_ram` | 布尔 | `true` | true/false | 显示 JVM 堆内存、系统内存与 GC 统计 |
| `show_gpu` | 布尔 | `false` | true/false | 异步 Windows PDH 显卡/显存监控（默认关闭，开启后在低优先级守护线程采样） |
| `show_optimizations` | 布尔 | `true` | true/false | 显示各项真实优化开关与运行时计数器 |
| `hud_scale` | 浮点 | `0.70` | 0.5–1.75 | HUD 缩放比例 |
| `hud_bg_alpha` | 整数 | `155` | 0–255 | HUD 背景透明度 |
| `show_bars` | 布尔 | `true` | true/false | 是否绘制 CPU/内存/显存进度条 |
