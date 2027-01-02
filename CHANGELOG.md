# 更新日志

版本号风格：`<模组版本>-<Minecraft 版本>`。

诚实性声明：
- **1.0.0 与 1.1.0 两个已发布版本之间的具体历史差异未考证**，本文件不编造；只记录可确认的取证事实与本轮可确认的改动。
- 质量修复轮改动发生在仓库工作树，当时撰写环境无 java/javac/gradle；**后续（2026-12-26）已在本机 JDK 21 真实编译通过（javac 零错误）**，实机 A/B 仍待服务端内存窗口。
- 本轮遵守硬约束：**运行时行为不变**（四个优化开关、HUD 显示内容、命令列表全部保留，mixin 刻意保持不注册）。后续追加的两处 mixin 签名修复与 issueTrackerURL 更正同样不改变运行时行为（mixin 仍未注册；URL 仅用于崩溃报告的"反馈"入口）。

## [2.5.0-1.21.1] Opt-4 区域冻结 + 15 项审计修复（2027-01-03，双端验证定版）

- **Opt-4 区域冻结**（`ChunkFreezeHandler`，零新增 mixin）：`/ctopt freeze here|rect|remove|clear|on|off|status`
  圈定矩形区块（≤16 区、单区边长 ≤128 区块、坐标钳制 ±30,000,000、去重），区内 Mob/物品实体每刻整刻取消、
  Create 系 Smart BE 全部停摆；区域写盘持久化（`freeze_areas` 分号分隔字段，修复维度 ID 冒号冲突）。
  语义为"行为卸载"非无损加速——只应圈选闲置区域；随机刻/计划刻不覆盖（无公开可取消事件，不为此上 mixin）。
- **审计修复 15 项**（高危 5：PDH 跨线程关机竞态与句柄泄漏、帧遥测 SORT_SCRATCH 竞态与渲染线程同步写盘、
  冻结区边界/溢出/并发锁、`/ctopt bench` 补 requires(2)、客户端扩展守卫先判重后插入；
  中危 6：`isVehicle()` 坐骑保护三处统一、冻结区物品独立于 items 开关、旁观者不计入保护距离、
  reload 全处理器刷新、配置空列表/NaN/特殊字符防护、build.gradle 版本统一；
  低危与架构 4：goal/push 计数拆分与 JSON 遥测补全、HUD 屏内钳制、冻结热路径 ResourceLocation 零字符串分配、
  GUI 新开关与 ClientHooks 跨端隔离）。
- **实机回归 8/8**（伙伴环境：NeoForge 21.1.268 / 8GB G1GC / Solas V3.9 / 同母版零建造冻结母版存档）：
  冻结边界三连拒收、items off 独立性（+7,375/2.5s）、无命名坐骑物理对照（带乘客落 Y=1.0 / 空马悬停 Y=8.0）、
  reload 刷 BE/清空列表/NaN 防护、HUD offset 1000 钳制截图、并发 bench JSON 遥测全字段。
- **实机 A-B-A 性能**（每阶段 10s 冲洗 + 25.5s 采样）：全关基线 MSPT 6.00 → 默认 4.59（−23.5%）→
  冻结 4.23（较全关 −29.5%，较默认再 −7.8%）→ 解冻回检 4.37 且冻结计数立即归零；
  冻结实体 2,405.4/s vs 理论 2,400（吻合 99.8%）、冻结 BE 1,310.3/s vs 理论 1,320（吻合 99.3%）；
  全程 0 Full GC；`BE=skipped` 严格 0（计数分流干净）。
- **专用服务端无头 RCON 冒烟 18/18**（本机补验，伙伴文档自认缺口）：v2.5.0 status 新格式、
  边界/重复/控制台 here 三连拒收与优雅降级、reload 持久化、items off 后冻结区实体计数独立增长
  （34,187 tick ≈ 95 牛×20×18s 理论吻合）、throttle/goal/be/fluid 旧命令全回归。
- 交付物：`createtrain_optimization-2.5.0-1.21.1.jar`（87,445B，
  sha256 `241445187AF260F4842509FEB9E8211E4F3F72F3CC82F2AD4B82D33A252031E5`，JDK 21 Gradle 正式构建）。

## [2.4.2-1.21.1] 统一 `/ctopt status` 节流开关显示语义（2027-01-02）

- **修正 `/ctopt status` 摘要中 `Throttle=` 显示语义**：与 `BE=en:<开关>,mixin:<注入>` 保持一致，改为 `Throttle=en:<开关>,mixin:<状态>`，避免执行 `/ctopt throttle off` 后总览行仍显示 `Throttle=true` 造成误读（此前实际拦截逻辑已正确停用，仅状态摘要展示处理器加载态）。

## [2.4.1-1.21.1] 合入审查修复与遥测口径补全（2027-01-01）

- **修复 `/ctopt reload` 漏刷方块实体节流器**：`OptCommands.reload()` 补全 `BlockEntityThrottleHandler.refreshFromConfig()`，手改 `createtrain_optimization.toml` 中 `be_throttle_*` 键后重载立即生效。
- **拆分 Opt-2b 决策与推挤计数并补全遥测 JSON**：
  - `OptimizationStats` 新增独立 `pushStepsSkipped`（`LivingEntityPushThrottleMixin`）与 `goalMixinLoaded` / `pushMixinLoaded` 实证标志，消除同一刻跳过 `serverAiStep` 与 `pushEntities` 时在 `goalStepsSkipped` 上重复累加的问题；`/ctopt status` 与 HUD 分别显示 AI 决策与推挤跳过计数（`目标(goal/push)`）。
  - `FrameTelemetryTracker` 导出的压测 JSON 补齐 `goal_steps_skipped`、`push_steps_skipped`、`be_ticks_skipped` 与 `mixins_loaded.goal_throttle / push_throttle / be_throttle`。
- **补全坐骑被骑乘豁免**：`EntityThrottleHandler` 三处门卫（`onEntityTickPre` / `shouldSkipGoalAI` / `shouldSkipFluidUpdate`）将冗余的 `e.isPassenger() || e.getVehicle() != null` 修正为 `e.isPassenger() || e.isVehicle()`，同时豁免乘客与正被骑乘的坐骑。

## [2.4.0-1.21.1] Opt-2b 远距 Mob 决策二级降频（2026-12-28，无头同场 A/B 定版）

- **新增 `MobGoalThrottleMixin` + `LivingEntityPushThrottleMixin`**：在 Opt-1 放行刻内部，
  对远距 Mob 按 `(gameTime + entityId) % goal_throttle_skip == 0` 相位执行
  `Mob.serverAiStep`（目标选择器/targetSelector/村民 customServerAiStep 等决策入口，javap 实证
  `protected final void serverAiStep()V`）与 `LivingEntity.pushEntities`（实体推挤扫描，
  内部 Level.getEntities→EntitySectionStorage 逐列遍历）。**移动/travel 完全不受影响**，只推迟决策。
- 相位设计吸取 fluid 教训：`goal_throttle_skip` 默认 **3**，与 skipFactor=4 互素，
  保证 Opt-1 放行刻中每 3 刻有 1 刻做决策（若取 2 会同余空转）。
- 豁免面与 Opt-1 共享：Boss/Warden、骑乘/被骑乘、命名/发光、黑名单命名空间、48 格近场、客户端侧。
- **无头同场 A/B（同 jar 2.4.0，goal off→on，288 牛+288 物品，双轮 4800 ticks/240s、TPS 20.00 恒定）**：
  - `LivingEntity.pushEntities` 400 → 176 ms（**−56%**）；其中 `Level.getEntities` 384 → 164（−57%）
  - `Mob.serverAiStep` 396 → 280 ms（**−29%**）；`GoalSelector.tick` 296 → 216（−27%）
  - 目标链合计 ≈800 → ≈460 ms/240s；其余链（Mob.tick 3,852、区块、物品）无回归。
  - 理论上限 −67%（每 3 放行刻跑 1），实测定在 −30~56% 区间：推挤类接近理论值，
    AI 决策类受两轮牛群行为随机性影响；如实报**实测区间**而非理论值。
- **`/ctopt status` 语义修正（用户游戏内验证反馈）**：`BE=` 字段此前只打印 mixin 标志，
  现改为 `BE=en:<开关>,mixin:<注入>` 双字段，杜绝"BE=true 误读为开关已开"的验收口径歧义；
  Throttle 段同时输出 `goal=` 计数。
- `set` 分支追加三条命令（RCON 冒烟实测根层回显通过）：`/ctopt set particleCullDistance <12-128>`、`/ctopt set memoryWarn <bool>`、`/ctopt set memoryPercent <60-98>`——至此模组全部可调项均可命令化，无需手改 toml。
- 配置 2 键（`goal_throttle_enabled=true` / `goal_throttle_skip=3`）、`/ctopt goal status|on|off|skip`、
  HUD"目标(n)"计数、O 键 GUI 未加（决策类保守，命令足够）。版本全链 2.4.0-1.21.1。
- 预期真机收益（如实）：无头牛场目标链 ≈0.33% 墙钟、伙伴 T2 车站含村民决策 ≈0.4%，
  本杠杆实收 ≈0.1-0.25% 墙钟，属"多点小收"型；不改变任何玩法吞吐。

## [2.3.0-1.21.1] Opt-3 方块实体节流：实现完成，实测为负结果，降级为实验特性默认关闭（2026-12-28）

- **新增 `SmartBlockEntityTickerThrottleMixin` + `BlockEntityThrottleHandler`**：在 Create 的
  `SmartBlockEntityTicker.tick(Level,BlockPos,BlockState,BlockEntity)` HEAD 处按
  `(gameTime + pos.asLong()) % be_throttle_skip` 相位跳过白名单 BE 的整刻 tick。
  白名单为**精确类名匹配**（Simple/Bracketed Kinetic、DirectionalShaftHalves、Speed/Stress Gauge 五类）——
  javap 实证磨粉机/搅拌器/风机/压力机等加工件同样直接继承 `KineticBlockEntity`，类继承匹配不可用。
- **无头同场 A-B-A 实测（153 根 `axis=z` 轴 + 6 台创造电机，`data get Speed` 三点读数 ±16.0f 确认通电旋转，
  2400 ticks/120s，TPS 20.00）**：`Level.tickBlockEntities` 全窗合计 **104 ms（0.09% 墙钟）**，
  即纯视觉动力 BE 每刻成本 ≈0.27µs。结论：**视觉轴没有可安全拿取的收益**；T3 轮 4,340ms 的重 BE
  属于加工件族——恰是本模组红线永不节流的部分。
- **决定（如实记录负结果）**：Opt-3 代码保留（命令/GUI/配置/计数齐全）但 `be_throttle_enabled`
  默认 `false`，定位为超大工厂（数千视觉 BE）用户的手动实验开关。CHANGELOG 不虚报任何降幅数字。
- **正向副产品**：
  - 命令树运行面回归门上线：无头服务端 RCON 实测 `/ctopt be|throttle|items|fluid status` 全部
    根层可达（覆盖 v2.2.0 审计发现的括号嵌套教训）。
  - mixin 活性实证：`be status` 回显 `mixin=true`；A1 窗口跳过计数 588,769→1,332,018 与
    B-off 窗口冻结形成因果对。
  - T1/T2 双端火车场景互证完成（见 docs/PERF_FINDINGS.md 第四轮）：contraption 本体 ≤0.7% 墙钟，
    **不需要火车实体节流**；用户本机第一大项 `tongdarailway` 每刻铺轨 2,908ms 属第三方 mod，
    建议场景侧拆除铺轨机（模组不代打第三方补丁）。

## [2.2.0-1.21.1] Opt-2 流体降频 + 物品实体节流 + 审计加固（2026-12-27）

- **新增 EntityFluidThrottleMixin**（本模组首个 vanilla 目标 mixin）：`Entity.updateInWaterStateAndDoFluidPushing`
  按 `(gameTime + entityId) % fluid_throttle_interval == 0` 相位放行，其余跳过并返回 `self.isInWater()` 维持当前流体状态。
  安全依据（javap 实证）：该方法唯一 vanilla 调用点 `Entity.baseTick` 对返回值直接 pop；
  门卫排除玩家、投射物、Boss（`Tags.EntityTypes.BOSSES` + Warden）、船/矿车（`BOATS`/`MINECARTS`）、骑乘/被骑乘、命名/发光、黑名单命名空间及客户端侧。
- **ItemEntity 纳入事件节流**（`throttle_items_enabled`，默认开）：javap 实证物品实体每刻做 **2 次**
  流体检查（自身 tick + baseTick），且 Opt-1 只覆盖 Mob。副作用（如实记录）：远距物品的 Age 计数同步
  减速（实际弃置存活时长约 ×skip_factor），拾取由 48 格距离闸门保证不受影响。
- **代码审计修复与加固（合并审查）**：
  - 修复 `/ctopt throttle ...` 命令树括号错位导致被误挂到 `/ctopt set throttle` 下的问题，恢复为一级子命令 `/ctopt throttle`。
  - 修复 `entity_throttle_distance = 0` / `fluid_throttle_distance = 0` 被误置为 `Long.MAX_VALUE` 反而关闭节流的逻辑反转 Bug（修正为 `-1L` 表示不限距离）。
  - 修复默认 `fluid_throttle_interval` 从 `2` 调整为 `3`（与 `entity_throttle_skip_factor = 4` 互素），解决相位同余导致已节流实体上流体降频空转的问题。
  - 修复默认黑名单中车万女仆 modId 拼写错误（`touhoulittlemaid` → `touhou_little_maid`），并补充 `railways`、`sable`、`aeronautics`、`cataclysm`、`dmr`、`superbwarfare`、`immersive_aircraft`、`swem` 豁免。
  - 清理冗余重复类文件与历史 v1.x 废弃文件，移除根目录二进制 JAR 跟踪。
  - `OptimizationStats` 的节流/流体计数改为 `AtomicLong`，移除 `EntityThrottleHandler` 热路径玩家遍历的迭代器分配并前置客户端/类型快筛。
  - `ModConfig` 统一单锁（移除冗余方法级 `synchronized`）；`PerformanceConfigScreen`（O 键 GUI）补齐实体节流、物品节流与流体降频 3 个开关；`FrameTelemetryTracker` 基准 JSON 补齐 `ticks_throttled`、`fluid_updates_throttled` 及 `fluid_throttle` 状态；全量对齐 `v2.2.0` 版本号。
- **无头服务端 A/B（同场 288 牛 + 288 物品实体 + y=100 石台 + forceload，240s / TPS 20.00 双轮恒定）**：
  - ItemEntity.tick 链 **24,896 → 4,740 ms（-81.0%）**；其中 noCollision 14,980 → 2,740（-81.7%）
  - EntityTickList.forEach **41,372 → 19,936 ms（-51.8%）**
  - 平均 tickServer 耗时（tickChildren inclusive / ticks）**14.35 → 10.46 ms（-27.1%）**
- 命令：`/ctopt throttle status|on|off|skip|distance|blacklist`、`/ctopt items on|off`、`/ctopt fluid status|on|off|interval|distance`；HUD 增加"流体(n)"计数；
  配置新增 4 键（见 docs/CONFIGURATION.md）。版本横幅/日志/GUI/gradle/mods.toml 全部对齐 `2.2.0-1.21.1`。

## [2.1.1-1.21.1] 节流相位修正 + 实机 A/B 定版（2026-12-27，伙伴数据包验证）

- **节流相位反转（伙伴实测发现）**：v2.1.0 每 N 刻只取消 1 刻（过保守，MSPT 无感）；
  v2.1.1 改为每 N 刻只放行 1 刻（N-1/N 取消）。字节码与 mods.toml 注记双向确认。
- **实机 A/B（官方 8.3.0 服务端包 + 客户端双端 227 mod + 290 牛 + 玩家 55-75 格距离）**：
  MSPT 中位 **11.72 → 6.78 ms（-42.1%）**；guardEntityTick -56.1%；Mob.tick -59.2%；
  同实体数对照（589 只）-37.2%；两轮 TPS 20.00 无 Can't keep up；监听器自身成本 0.16%。
  数据包：`ctopt-ab-testdata-2.1.1.zip`（jar sha256 26077a6a…，本报告数字已独立复现）。
- **口径勘误**：本文档与 PERF_FINDINGS 早期"spark 样本数"排名（含 -97.1%）把 field6 行号
  误当计数，全部作废；正确指标为 field8 inclusive 毫秒。方向性结论经正确口径复核成立。

## [2.1.0-1.21.1] 合并上游 v2.0.0 与 Opt-1（2026-12-27）

### 合并
- 以开发伙伴的上游 main（ad665f87，v2.0.0）为底：保留其 4 个真注册 mixin
  （Struts CME 修复、粒子爆发守卫、远距阴影剔除、Registrate 重复注册守卫）与
  AsyncHardwareMonitor/FrameTelemetryTracker/OptimizationStats 子系统。
- 移植本分支 Opt-1 远距实体 AI 节流（entity/EntityThrottleHandler，纯事件零 mixin）：
  配置 4 键、`/createtrain_opt throttle` 子命令、HUD 真实计数行（含累计取消 tick 数）。

### 修复（v2.0.0 回归项）
- ModConfig：saveConfig 改临时文件+原子替换（崩溃不再截断配置）。
- ModConfig：readConfig 逐行容错（坏行跳过并告警，不再整文件回默认）。
- ModConfig：布尔解析换 parseBool（true/1/yes/on；非法值告警并保留原值）。
- 所有配置字段 volatile（渲染线程读、服务端写）。
- `enable_memory_guard` 更名 `show_memory_warning`（它本就只是 HUD 提示，无实际防护行为；
  旧键名仍可读，写盘只用新键）。

### 验证
- javac 19 class 全绿（离线类路径：neoforge client 补丁优先于 vanilla srg，
  `Particle.getPos()` 等 NeoForge 注入方法由此可见）。
- 专用服务端：`Done (1.337s)`、mixin 应用错误 0。
- 离线 jar：createtrain_optimization-2.1.0-1.21.1.jar（40 条目，sha256:3387b1d3876eed83…）。
- **压测 A/B 完成（2026-12-27）**：同场 288 牛 + 动力网络，实体 tick 链采样
  25,629 → 743 —— **该数字后证实口径错误（field6=行号非采样数），已作废**；
  正确效果以 8.3.0 双端实机 A/B 数据包为准：**MSPT 中位 11.72 → 6.78 ms（-42.1%）**，
  Mob.tick -59.2%，TPS 全程 20.00（见 2.1.1 段）。
  事件链绝对量恒定（+6.6%≈噪声，监听器边际成本≈0）；两轮 TPS 均 20.00 无行为副作用。
  报告：profile-2026-12-27_01.21.25 / 11.56.03.sparkprofile（config/spark/）。

## [1.2.0-1.21.1] 首个真实优化：Opt-1 远距实体 AI 节流（2026-12-26）

### 新增
- **Opt-1 实体 AI 节流**（`entity/EntityThrottleHandler`）：基于作者本人整合包实机
  `/spark` 报告（见 docs/PERF_FINDINGS.md）——Server thread 最大热区是实体 tick 链，
  本项以 NeoForge 公开可取消事件 `EntityTickEvent.Pre` 做固定相位节流
  （`(gameTime + entityId) mod N == 0` 且距最近玩家 > 阈值才取消），
  零 mixin、零 mods.toml 注册，与 Sable/Lithium/C2ME 正交。
  硬编码豁免：玩家、投射物、骑乘/被骑乘、命名/发光实体、黑名单命名空间。
- 配置 4 键：`entity_throttle_enabled`（默认 true）、`entity_throttle_skip_factor`
  （默认 4，钳制 2–20）、`entity_throttle_distance`（默认 48，0–512）、
  `entity_throttle_blacklist`（默认含 create/tacz/touhoulittlemaid 等 9 命名空间）。
- 命令 `/createtrain_opt throttle status|on|off|skip|distance|blacklist`（写盘+即时生效）。
- HUD 优化块新增**真实** ✔ 行（显示当前 skip/dist，配置签名缓存同步）。
- 配置界面新增"实体 AI 节流"开关按钮。
- 版本号对齐 1.2.0-1.21.1（build.gradle / neoforge.mods.toml / README）。

### 验证
- javac（JDK 21，官方名 mc 类路径 + neoforge universal）编译全绿；
  `EntityTickEvent$Pre implements ICancellableEvent` 由 javap 对 universal 实证。
- verify_invariants 183/183 PASS；注入 3 缺陷红测全部点名。
- 相位仿真：cancel 率精确 1/N，拍间负载均衡。
- **实机进展（同日 22:39/22:48）**：无头专用服务端跑通（`Done (1.3s)` + RCON + spark 剖析）。
  压测基线定位 **Create 动力学 BigDecimal = 18.8% tick 采样**（Opt-2 立项依据，见 PERF_FINDINGS 第二轮）。
  Opt-1 首轮 A/B **判定无效**（对照轮混入 mod 类加载 startup 噪音；压测场实体链负载近零无考核面）——
  重测配方写入后续实机验证方案，Opt-1 收益数值待重测，不得引用首轮对比。

## [未发布] 工作树内部质量修复（2026-12）

### 修复与加固

- **ModConfig**（`config/ModConfig.java`）
  - 21 个字段全部加 `volatile`，保证渲染线程读取可见性。
  - `loadConfig` / `reloadConfig` / `autoTuneHardware` / `saveConfig` 共用同一把锁（`LOCK`），消除读写交错。
  - 保存改为"写临时文件 + `ATOMIC_MOVE` 原子替换"，文件系统不支持原子移动时回退普通替换；写盘中途崩溃不再留下被截断的配置。
  - 解析 try/catch 移进逐行循环：单行损坏只警告并跳过该行，不再让后续所有 key 失效。
- **SafeThreadPoolManager**（`threadpool/SafeThreadPoolManager.java`）
  - 不再启动即建池（旧版 16 核 auto 档会白养 3 池 × 14 = 42 条空转线程），改为按需创建。
  - `resizeThreadPool` 全程持锁；旧池 `shutdown()` + `awaitTermination(5s)` 等在途任务结束，超时才 `shutdownNow()`，避免丢弃排队任务。
  - 新增 `shutdown()`；删除零调用的 `getActiveWorkerCount()`。
- **PerformanceHudOverlay**（`hud/PerformanceHudOverlay.java`）
  - 调试日志改为有界队列（256）+ 独立 daemon 写线程（`CreateTrain-HUD-Log`），渲染线程不再碰磁盘；队列满静默丢弃，保帧率优先。
  - 日志超 1MB 轮转一份备份（`createtrain_debug.1.log`）。
  - `showGpu=false` 时不再每秒执行 PDH 查询与注册表读取。
  - **渲染路径行缓存**：行列表与布局宽度从每帧构建改为仅在每秒采样、FPS 变化、配置签名变化或档位变化时重建（`rebuildLines()` / `configSignature()` 已接入 `onRenderGuiPost()`），渲染帧内复用缓存，减少渲染线程每帧对象分配与 GC 压力；渲染像素与行为完全不变。**无任何实测百分比或 FPS 提升数据。**
- **SablePhysicsThreadSafetyMixin**（`mixin/SablePhysicsThreadSafetyMixin.java`）
  - 用每线程加锁深度计数（ThreadLocal）取代"HEAD/RETURN 各读一次配置"，消除开关中途被改导致 RETURN 处 unlock 未持锁的 `IllegalMonitorStateException`；保留可重入嵌套。
  - **已知未修**：异常路径漏锁（HEAD 加锁后目标方法抛异常则 RETURN 不执行）。Mixin 0.8 无 THROW/ATHROW 注入点，彻底修复需引入 MixinExtras。见 docs/KNOWN_ISSUES.md KI-4。
- **Mixin 签名地雷修复（KI-3）**：
  - `ChunkIOAsyncSaverMixin`：`ChunkStorage.write` 在 1.21.1 返回 `CompletableFuture`，handler 由 `CallbackInfo` 改为 `CallbackInfoReturnable<CompletableFuture<Void>>`（修复前补注册会抛 `InvalidInjectionException`）。
  - `MultithreadedEntityTickerMixin`：`guardEntityTick` 实际声明在 `net.minecraft.world.level.Level`（官方 mappings 核实），目标类由 `ServerLevel` 改为 `Level`。
  - 两者方法体仍为纯注释——修复的是签名，不是实现；mixin 仍未注册。
- **neoforge.mods.toml**：`issueTrackerURL` 由 `lango578/Create-Train` 更正为本仓库 `create-train-optimization-mod`。
- **CreateTrainOptimizationMod**（主类）
  - 去掉构造器 eagerly 建池。
  - 挂 `ServerStoppedEvent` → `SafeThreadPoolManager.shutdown()`。
- **build.gradle**：version 从 `1.0.0` 对齐到 `1.1.0-1.21.1`（与 mods.toml 一致）。

### 新增

- `LICENSE`（MIT，与 mods.toml `license="MIT"` 声明一致；已发布 jar 内此前不含许可证文本）。
- **Gradle wrapper**：`gradlew` / `gradlew.bat` / `gradle/wrapper/gradle-wrapper.jar` / `gradle-wrapper.properties`（Gradle 8.14.2-bin，含发行版 SHA-256）。仓库旧快照无 wrapper，本轮补齐。
- `assets/createtrain_optimization/lang/en_us.json` 与 `zh_cn.json`（补齐 O 键按键与分类翻译；写法照 NeoForge 官方 1.21 MDK 模板，该模板不需要 pack.mcmeta）。
- 全套开源社区文档与说明文档（README 重写、CONTRIBUTING、CODE_OF_CONDUCT、CHANGELOG、SECURITY、docs/CONFIGURATION、docs/COMMANDS、docs/ARCHITECTURE、docs/KNOWN_ISSUES、docs/BUILDING、.github 模板、.gitignore 补全）。

### 验证状态

- 上述全部改动（含 HUD 渲染行缓存与 Gradle wrapper）均已在工作树完成，但**未经编译或运行验证**（撰写环境无 java/javac/gradle），**尚未构建发布**。
- 仍缺：CI 工作流、自动化测试、实机冒烟验证（见 docs/KNOWN_ISSUES.md KI-13）。

### 仍保持不变的（属特性取舍，不是遗漏）

- 四个 mixin 全部不注册（mods.toml 无 `[[mixins]]`）：签名地雷已修复（KI-3），但优化本体未实现、Sable 目标类未验证，注册仍无收益，故继续不补。
- 三个"优化"mixin 仍为空壳：多线程区块存盘 / 并发区块加载 / 实体与机械并发 Tick 仍为**未实现**——不实现不是遗漏：区块并行化会破坏 vanilla mailbox 的 region 写入顺序（KI-5 坏档），实体并发 Tick 在 MC 里不成立（KI-7）。要做出真实优化应基于瓶颈测量另行设计。
- Sable 锁仍只取读锁（KI-4：彻底互斥需上游写路径配合 + MixinExtras）。

## [未发布] 第四轮：真实可测的优化标尺——TPS/MSPT 监控（2026-12-26）

- HUD 新增"服务端 TPS / MSPT"行（`show_tps` 默认开）：数据源为官方 `MinecraftServer.getAverageTickTimeNanos()`，公式与 F3 一致（TPS = min(20, 1e9/平均ns)）；每 1 秒采样，颜色阈值 ≥19.5 绿、≥15 黄。纯多人客户端读不到服务端时显示"不可用"，不报错。
- GUI 新增"服务器TPS"开关按钮；配置文件新增 `show_tps` 键。
- **为什么这是本模组当前唯一"真实效果"路线**：审计已用证据链证明四个招牌"优化"要么与 vanilla 重复（区块 IO 本就异步），要么有害（region 乱序写入=坏档、实体并发=崩火车）；Sable 上游仓库声明"no LLM contributions"且自身已内置 `VoxelShapeMixin` 线程安全补丁——其"防爆锁"即使做真也大概率重复上游工作。与其交付测不出效果的赌博代码，本模组先把**测量能力**做扎实（TPS/MSPT/FPS/CPU/内存/显存），让任何优化（本模组未来的、或第三方的）都能被量化验收。
- 另见 README"真实提速路线"：整合包要提 FPS/TPS，成熟第三方优化模组（客户端 ModernFix/ImmediatelyFast/FerriteCore/EntityCulling，服务端 Lithium/Krypton 等）是目前唯一有公认实证的路径。
- 验证：TPS 行文案与 `show_tps` 键已入不变量检查；分配点核对复核通过。**仍未经编译与运行验证。**

## [未发布] 第三轮：剩余 BUG 修复（2026-12-26，用户解除"行为不变"约束）

- **HUD 诚实化（KI-6）**："运行优化项"列表不再按配置开关显示假 ✔——四行如实标注 `✘ 未实现` / `✘ mixin 未注册`，"硬件档位"行标注"仅参数，无消费者"。
- **启动日志诚实化**：`onCommonSetup` 不再打印 "All Adaptive Optimization Patches ACTIVE"，改为如实描述已注册能力与未生效项。
- **mods.toml description 更正（KI-8）**：去掉 "Thread-safe … fixes Index -1 rehash crash"、"Safe multithreaded …"、"Fully compatible with …" 三处无依据宣称，改为"当前已交付 + 未实现"两段式描述。
- **线程数持久化（KI-9）**：新增覆盖键 `io_thread_pool_size` / `chunk_load_thread_pool_size` / `entity_thread_pool_size`（0=自动）；`set threads` 经 `ModConfig.applyThreadOverride()` 写盘且 reload 后仍生效；`profile` 切换不再冲掉手动值。`SafeThreadPoolManager.resizeThreadPool()` 移除，改为 `rebuild()`（只在池存活时重建）。建池下限 `Math.max(2,...)` → `Math.max(1,...)`，与命令范围对齐；命令范围扩为 0–64 并新增确认消息。
- **`medium` 独立公式（KI-10）**：`max(2, cores/2)`，不再与 `auto` 相同。
- **布尔解析（KI-11 部分）**：`parseBool` 接受 `true/1/yes/on`、`false/0/no/off`（忽略大小写）；非法值保留当前值并 WARN。
- **Sable 泄漏封顶（KI-4 部分）**：HEAD 入口自愈上一调用的残留锁（每线程深度封顶 1）；持锁标记改 0/1 语义。彻底 try/finally 仍待 MixinExtras。
- **产物 jar 移出版本库（KI-12）**：两个根目录构建产物 jar `git rm --cached`（本地文件保留）；`.gitignore` 已有对应规则。
- **文档同步**：README / CONFIGURATION / COMMANDS / ARCHITECTURE / KNOWN_ISSUES 全部改口到上述新状态。
- 验证：不变量检查扩至 **178 项，0 失败**（新增 HUD 真实标注、命令链 rebuild、持久化键、medium 公式、parseBool、自愈存在、mods.toml 无虚宣），对应注入缺陷全部变红；jar 解除跟踪以 git ls-files 核验。**仍未经编译与运行验证。**

## [1.1.0-1.21.1] 已发布（历史差异未考证）

可确认的取证事实（解包 `createtrain_optimization-1.1.0-1.21.1.jar`）：

- mods.toml `version="1.1.0-1.21.1"`。
- jar 内含 `createtrain_optimization.mixins.json`，但 mods.toml **无 `[[mixins]]` 注册块** → 该版本 mixin 同样全部不生效。
- jar 内**无 LICENSE、无语言文件**。
- 与 1.0.0 的具体代码差异：**未考证**，不予记述。

## [1.0.0-1.21.1] 已发布（历史未考证）

可确认的取证事实（解包 `createtrain_optimization-1.0.0-1.21.1.jar`）：

- mods.toml `version="1.0.0-1.21.1"`。
- 同样含 mixins.json 但无 `[[mixins]]` 注册块；无 LICENSE、无语言文件。
- 是否为首个公开版本、当时功能范围：**未考证**，不予记述。
- 旧版 README（353 字节）宣称三项优化与 Sable 修复可用——**该宣称与取证事实矛盾，已在本轮 README 重写中纠正**。