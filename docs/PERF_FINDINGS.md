# 真实世界性能证据（用户整合包 /spark 报告分析）

> 本文档是本仓库**唯一一份来自真实游玩环境的性能数据**。
> 数据来源：作者本人的 1pack-test 实例 `config/spark/profile-2026-11-16_21.01.31.sparkprofile`
> （2026-11-16 21:01 游玩"新的世界"时用 `/spark profiler start` 采集，Server thread，894 个采样 chunk）。
> 解析方式：自研 protobuf wire-format 解析（无外部依赖），脚本 `tools/parse_sparkprofile.py`。

## 怎么读这些数字

- 每个方法行带一个整数计数（spark 聚合树内该节点子树的采样命中数）。
- **同一方法会以多条边出现**（多个调用路径），排序时按方法名做了求和。
- 采集时段包含**区块加载/升级**（世界刚进），所以区块系统链偏高；
  它证明"卡顿与区块访问强相关"，但**不能**当作"跑火车时"的分布——那需要单独场景复采。
- 因此下表只用于**方向判断**，绝对百分比不可引用。

## Top 热点（Server thread，去重求和，前 20）

| 计数 | 方法 | 归属 |
|---|---|---|
| 1,628,035 | `Entity.redirect$lja000$sable$collideRedirect` | **Sable**（实体物理重写） |
| 1,123,122 | `ServerChunkCache.wrapMethod$fgd000$c2me_base$instrumentGetChunk` | **C2ME** 区块访问包装 |
| 1,085,340 | `Entity.handler$ipl000$alexscaves$ac_collide` | Alex's Caves 实体钩子 |
| 813,110 | `Entity.wrapOperation$lja000$sable$moveInject` | **Sable** 移动注入 |
| 633,392 | `Level.getBlockState` | 原版方块查询 |
| 544,323 | `Entity.handler$kbm007$ars_nouveau$onTick` | Ars Nouveau |
| 479,987 | `Entity.getInBlockState` | 原版实体方块状态 |
| 431,277 | `LivingEntity.handler$ina000$tacz$onTickServerSide` | TACZ |
| 393,921 | `Entity.wrapMethod$kam000$ars_nouveau$wrapGravity` | Ars Nouveau |
| 358,328 | `Entity.sable$isOccluded` | Sable 流体遮挡 |
| 358,208 | `Entity.handler$lmc000$sable$updateFluidHeightAndDoFluidPushing` | Sable 流体推动 |
| 344,827 | `Entity.modifyReturnValue$kki000$create$onFireImmune` | Create |
| 295,444 | `Entity.lithium$CollideMovement` | **Lithium** 碰撞重写 |
| 294,112 | `Entity.collideBoundingBox` | 原版 AABB 碰撞 |
| 285,636 | `LivingEntity.getSynReloadState` | TACZ 换弹同步 |
| 272,514 | `Entity.updateFluidHeightAndDoFluidPushing` | 原版流体 |
| 248,210 | `Entity.handler$lhg000$sable$preGetOnPos` | Sable |
| 228,800 | `Entity.handler$nci000$petrolpark$postEntityFallOnEvent` | Petrolpark |
| 197,930 | `Entity.wrapOperation$fgl000$swem$tickLeash` | Starfish 系 |
| 153,244 | `Entity.create$forCollision` / `getIntersectingContraptions` | **Create 列车碰撞查询** |

（区块加载链另计：`UpgradeData.upgrade`、`LevelChunk.postProcessGeneration`、
`c2me chunksystem.*`、`gadgetsandgizmos invalidateDockStock(741)←chunkLoaded(70)`。）

## 三个硬结论

1. **实体 tick 的物理/方块链是全包最大的服务端热区**。
   每个实体的 `tick` 路径上叠了 **10+ 层 mixin**（Sable、Lithium、C2ME、Alex's Caves、
   Ars Nouveau、TACZ、Create、Petrolpark、SWEM…）。热的是**链条叠加后的总开销**，
   不是某一个 mod。
2. **这解释了"现成优化模组与本包冲突"的本质**：
   Sable 已经重写了 `Entity.collide/move`，Lithium 重写了 `collideBoundingBox`，
   C2ME 重写了区块系统。任何再往 `Entity.tick`/`Level.getBlockState` 打通用优化 mixin 的 mod
   （包括本仓库原设计的 `MultithreadedEntityTickerMixin`）都必然与它们对撞——
   这正是 `docs/KNOWN_ISSUES.md` KI-7"多线程实体崩火车"的现场版。
3. **本模组唯一的差异化安全空间**：不做"更狠的 hook"，而做**减少调用次数**——
   即在不碰 Sable/Lithium/C2ME 已重写方法的前提下，
   削减每 tick 进入这些热方法的频率（票证驱动的列车沿线区块预取、远离玩家的非机车实体
   AI 节流、contraption 静止休眠）。这些是"少调用"而非"改语义"，与现有 hook 正交。


## ⚠ 口径更正（2026-12-27，实机 A/B 数据包复核后）

本文最初的排名表把 spark protobuf `StackTraceNode` 的 **field 6（源码行号）误当成了采样计数**，
所有"计数"数字（如 collideRedirect 1,628,035）**作废**。正确指标是 **field 8 = packed doubles，
每 4ms 采样窗的 inclusive 毫秒数**。用正确口径重算 2026-11-16 用户实机报告（60s 窗）：

```
tickServer 16,556 ms → tickChildren 14,644 → ServerLevel.tick 13,056 ms
  ├─ EntityTickList.forEach   9,328 ms   ← 实体 tick = ServerLevel 耗时的 71%
  ├─ ServerChunkCache.tick    2,276 ms
  ├─ sable tickPlotContainer    908 ms
  └─ tickBlockEntities          372 ms
```

**"实体 tick 链是服务端最大热区"的方向性结论经正确口径复核后依然成立**（且更硬），
mixin 链叠加（sable/ars/tacz/create 标记出现在毫秒榜前列）也成立；
仅绝对数字以本节为准。旧表格保留作方法记录，引用请用本节数字。

## 待办（验收口径）

- [ ] 内存允许时：9 jar 火车子集服务端（`tools/subset_train.txt`）跑通 → 基线 profile。
- [ ] 全 236 mod 服务端 + "新的世界"存档 + `/forceload` 火车区 → 复采"跑火车"场景分布。
- [ ] 每实现一个"少调用"优化，A/B 对比平均 tick 时长与 `Entity.*` 链命中数下降幅度。

## 复现命令

```bash
# 解析报告（任意 spark .sparkprofile，gzip 或裸 protobuf 自适应）
python -I -X utf8 tools/parse_sparkprofile.py <path.sparkprofile>
```

---

## 第二轮证据：离线专用服务端压测（2026-12-26，火车核心 14 jar + spark）

场景：平坦世界 forceload 32×32 + 288 牛 + 3 排 1000RPM 包配链轮轴组（encased_chain_drive）。
240s / 4806 ticks / **TPS 20.00**；报告 `config/spark/profile-2026-12-26_22.39.29.sparkprofile`。

| 链 | 采样 | 占比 |
|---|---|---|
| **Create 动力学（BigDecimal 转速/应力计算）** | 94,281 | **18.8%** |
| 事件/反射（MethodHandles/MethodType） | 56,202 | 11.2% |
| 区块 | 14,284 | 2.8% |
| 实体 tick 链 | 1,002 | 0.2%（**平坦牛不寻路，无靶**） |

**结论 4（新）**：高速动力网络的 `BigDecimal` 运算是 Create 场景的真实大头，且 Sable/Lithium/C2ME
均不覆盖此域——本模组 Opt-2（动力学计算优化）的立项依据。
**结论 5（新）**：Opt-1（实体节流）的首轮 A/B **判定无效**：对照轮把新 mod 类加载的
startup 噪音（`jdk.nio.zipfs.ZipFileSystem` 系列）混进了剖析窗口，两轮不同源；
且本压测场实体链负载近零，节流无考核面。重测配方：羊群+障碍寻路场 + 两轮同 60s warmup +
以实体链**绝对量**下降为验收线（见下文第三轮实机复测）。

## 第三轮证据：离线专用服务端压测（2026-12-26 23:09 / 23:20，羊群障碍场）

场景按 §2A 配方重跑：平坦世界 forceload 32×32 + 400 羊 + 两道石砖墙（z=10/20，两层）；
两轮同一 `stress_bench2.py`（60s warmup、开服前清场重建世界、30s 散开后 240s 剖析）。
报告：base `profile-2026-12-26_23.09.50.sparkprofile`（483,032 采样）；
mine `profile-2026-12-26_23.20.53.sparkprofile`（626,768 采样，从在线 viewer `bytebin.lucko.me/cPVYWQkMAN` 下载，原因见下）。

| 链（聚合口径，含存盘序列化） | base | mine | 占比 base→mine |
|---|---|---|---|
| 实体 tick 链（聚合口径） | 1,776 | 8,691 | 0.4% → 1.4% |
| Create 动力学（BigDecimal） | 68,051 | 101,824 | 14.1% → 16.2% |
| 区块 | 11,689 | 13,953 | 2.4% → 2.2% |
| 事件/反射（MethodHandles/MethodType） | 42,376 | 39,973 | 8.8% → 6.4% |

**结论 6（新）**：这组 A/B **仍不能作为 Opt-1 有效或无效的依据**，四条证据：
1. **负载不足**：两轮均无 `Can't keep up`、TPS 20.00；羊在平地 AI 基本不寻路，
   `navigation/collide/move` 等实体 AI 链两轮都未进 Top，节流仍无考核面。
2. **实体链口径被存盘序列化污染**：聚合命中的"实体"条目几乎全是区块存盘序列化
   （`LivingEntity.getSleepingPos / isFallFlying / getSharedFlag / AttributeInstance.save`、
   `Entity.saveWithoutId/save`），不是 tick AI/碰撞链；存盘时机随机，两轮不可比。
3. **两轮仍不同源**：mine 轮剖析窗内残留 `jdk.nio.zipfs.ZipFileSystem` 类加载噪音
   （initDataPos +4830、read +4727、fill +4614、readAt +3765），总量 +29.76% 不能归因到节流。
4. **无头场语义受限**：服务端无玩家实体，`level.players()` 为空，Opt-1 的近邻判定直接短路，
   全部 Sheep 落入"远距"被节流；这是极端全节流场景，其采样幅度不能外推到玩家在场的真实场景。

**已证实的挂载事实**：被测 jar 与 dist 产物 SHA256 一致（前 16 位 `6675eee00ae265c2`），
mine 轮日志 `Common setup complete. Active: HUD / commands / config / entity-throttle`，Opt-1 监听器确已注册；
未观察到监听器自身在事件/反射链上带来净增（该链净降 5.7%，但样本不可比，不作结论）。

**仪器缺陷（已修，sb5 轮验证）**：spark 1.10.124 在报告上传成功后不留本地文件（上传失败才回退本地）；
`profiler start/stop` 带 `--save-to-file` 强制落盘。sb5 轮（base，标签 `sb5`）已验证本地落盘成功：
`profile-2026-12-26_23.49.23.sparkprofile`（189,331 字节，636,367 采样，可离线解析）；
该轮 BigDecimal 父链复核仍全部落在 spark `TpsRollingAverage`，再次佐证结论 7。
对比口径已把存盘序列化条目从"实体链"剔除（见上"口径修正"表）；`forceload` 坐标由 `~` 占位改为绝对整数。
**待办**：加码负载（更多羊/更密障碍，必要时僵尸+暗顶）重跑到基线出现 TPS<20 或实体 AI 链进榜；
玩家在场场景需正版客户端连 `localhost:25599`（RCON 无头场无法注入玩家实体）。

## 第三轮补充：口径修正与 Opt-2 归因复核（2026-12-26 23:40 后）

### 口径修正：实体 tick 链剔除存盘序列化条目

`ab_profiles.py` 实体链口径已排除存盘/网络同步条目（`save / serialize / PoiManager / Brain /
getSleepingPos / isFallFlying / getSharedFlag / AttributeInstance / EntityStorage /
PersistentEntitySectionManager / trackedEntity / broadcast / sendChanges / Teleport /
ChunkMap` 等）。用修正口径重跑第三轮两份报告：

| 链（修正口径） | base | mine | 占比 base→mine |
|---|---|---|---|
| 实体 tick 链（AI/碰撞） | 31 | 31 | 0.0% → 0.0% |
| Create 动力学（BigDecimal） | 68,051 | 101,824 | 14.1% → 16.2% |
| 区块 | 11,689 | 13,953 | 2.4% → 2.2% |
| 事件/反射 | 42,376 | 39,973 | 8.8% → 6.4% |

修正后实体 AI/碰撞链基数仅 31 采样（近零），证实此前 1,776→8,691 的"实体链"几乎全是
存盘序列化噪音；无头平地羊场对 Opt-1 仍无考核面。

### 结论 7（新，推翻第二轮结论 4 的归因）：BigDecimal 热点是 spark 仪器自身开销，不是 Create 动力学

还原 spark 扁平节点表父链（`trace_tree.py`，字段 9=childrenRefs 索引反查父节点）后，
第三轮 base 报告 21 条 `java.math.BigDecimal.*` 叶子的调用父链全部落在：

```
SparkTickStatistics$TpsRollingAverage.add
  └─ BigDecimal.add / multiply / subtract / divide / bigMultiplyPowerTen /
     divideAndRound / needIncrement …
```

即 **spark 每 tick 用 BigDecimal 滚动平均算 TPS 均值**，属测量仪器自身开销，与 Create 动力学无关。
二进制扫描复核：create-1.21.1-6.0.10.jar 全部 2,692 个 class 常量池**零** BigDecimal 引用；
`KineticNetwork` 字段为 `float currentCapacity/currentStress`，`BlockStressValues` 用 double/Double。
整包内仅 dragonlib（`NumberProperty`）、ldlib2（`LocalizedNumberText`，GUI 数字文本）各 1 个 class 引用 BigDecimal。

同一份 base 报告里 `com.simibubi`（Create 本体）合计仅 2,225 采样 / 483,032 ≈ **0.5%**，
Top 为 `GlobalRailwayManager / MinecartController / TrainMapSync / TickBasedCache` 等，
并非动力学计算大头。

**对 Opt-2 的影响**：交接包 §2 与第二轮结论 4"高速动力网络 BigDecimal 是 Create 场景真实大头、
Sable/Lithium/C2ME 不覆盖、据此立项 Opt-2"的归因**不成立**——这份无头基准上 Create 本体占比 0.5%，
头号 BigDecimal 热点是 spark 自身 TPS 统计。**Opt-2 暂不立项**：需在玩家在场、列车实际运行的真实场景
复采后，再核实 Create 动力学链是否存在可优化热点；在拿到可比运行证据前，不改动 Create 计算语义
（BigDecimal→double 属精度变更，须有转速读数对比背书）。

> 更正：上文第二轮"结论 4（BigDecimal 18.8% 是 Create 动力学真实大头）"归因作废，以本结论 7 为准。

---

## 第三轮证据：Opt-2（流体降频 + 物品实体节流）立项依据（2026-12-27，正确毫秒口径）

数据源：实机 A/B 数据包（官方 8.3.0 + 227mod + 290 牛，base 226s / v2.1.1 239s），
工具：`tools/tree_ab.py`（inclusive 毫秒）。

1. **流体链绝对量**：base 轮 `Entity.baseTick → updateInWaterStateAndDoFluidPushing` 2,544ms
   （1.1% 墙钟），内部 `updateInWaterStateAndDoWaterCurrentPushing` 2,260ms；
   v2.1.1 轮（Opt-1 已生效）该链降至 864ms，仍随近场存活实体存在。
2. **javap 实证（neoforge-21.1.266-client.jar）**：
   - `protected boolean Entity.updateInWaterStateAndDoFluidPushing()`（NeoForge 补丁签名 ()Z）；
   - `Entity.baseTick` 是 Entity 类内唯一调用点，且 **返回值直接 pop**——mixin 取消返回 false 无调用方语义风险；
   - `ItemEntity.tick` 另有 1 次直接调用（grep 计数=1），即物品实体每刻做 **2 次** 流体检查；
   - `ExperienceOrb` 0 次调用，不在受益范围。
3. **ItemEntity tick 链**：base 轮 `tickNonPassenger → ItemEntity.tick` 1,660ms（0.7% 墙钟）。
   Opt-1 相位取消只覆盖 Mob，物品完全未节流——这是纯增量。
4. **剩余实体链构成（v2.1.1）**：guardEntityTick 20,608ms 中 Mob.tick 8,180、鱼/僵尸/爬行者/骷髅
   合计 ≈4,200ms——经核对大头在 alexscaves 黑名单命名空间（有意豁免，防 mod 冲突），不强行吃。
5. **结论**：Opt-2 = 流体更新按 `(gameTime+id)%fluid_throttle_interval` 相位降频（mixin 门卫，默认 `interval=3` 与 `skip=4` 互素、距离 32 格、豁免玩家/投射物/Boss/船/矿车/黑名单）
   + ItemEntity 纳入 Opt-1 事件节流（复用 skip=4/dist=48）。已知代价：远距物品 Age 计数同步减速
   （弃置物品实际存活时长约 ×4），远距实体出水/入水判定延迟 ≤2 刻。开关独立：
   `throttle_items_enabled` / `fluid_throttle_enabled`。

---

## 第四轮证据：真火车场景 T1/T2 双端互证（2026-12-28，Opt-3 定靶）

数据源：伙伴《T1-T2 采集包》（290mod 新环，4 列车车站 A-B-A）与用户本机《T1T2 采集包》
（373mod 实机存档，含铜达铁路等差异 mod）。分析工具：`tree_ab.py` 父→子边口径（field 8 毫秒）。

1. **火车本体不需要节流（双端一致）**：carriage_contraption tick 0.04–0.11%、
   GlobalRailwayManager.tick 0.12–0.41%（伙伴 T2 四车）、用户本机列车专属节点 648–1,208ms
   （0.36–0.67%）。v2.2.0 对 Create 实体的豁免设计维持不变。
2. **用户本机 RotationPropagator "20,980ms（11.7%）"系类名前缀聚合重复计数**：逐边口径实际
   `KineticBlockEntity.attachKinetic → RotationPropagator.handleAdded` 1,268–1,360ms（0.7%），
   伴随 `TrackBlock.tick → TrackPropagator.onRailAdded` 372–760ms。触发源是组车/接轴/铺轨瞬间，
   非稳态成本。
3. **用户本机第一大新热点属第三方 mod**：`tongdarailway TrackSpawnerBlockEntity.tick →
   placeCurveTrack → Level.setBlock` 2,908ms（1.6%）+ 其引发的轨道/动力重传播连锁。
   该 mod 在方块实体 tick 内每刻放置弯道——按红线不为其打补丁，已建议用户场景侧处理。
4. **Opt-1/2 在骑乘场景照常生效**：用户本机 EntityTickList.forEach A-B-A =
   14,584（开）→ 23,368（关）→ 18,560（回开）ms；伙伴 T2 = 9,012 → 10,128 → 8,404ms。
5. **Opt-3 靶维持 T3/T4 结论**：`SmartBlockEntityTicker.tick`（用户本机 T1 轮 3,452ms≈1.9%，
   伙伴 T3 4,340ms≈2.4%）。实现为精确类名白名单（KineticBlockEntity 直接子类含磨粉机/风机等
   加工件，类继承匹配不可用）：Simple/Bracketed/DirectionalShaftHalves/SpeedGauge/StressGauge。
6. 环境差异记录：用户本机 NeoForge 21.1.234/JDK25/373mod ≠ 伙伴 21.1.268/8.3.0 基底——
   后续验收以"两端都跑 A-B-A"为准绳。

---

## 第六轮证据：Opt-2b（远距 Mob 决策二级降频）立项依据（2026-12-28）

数据源（毫秒口径，父→子边）：
- j220 牛场（2.2.0 全开，240s）：`Mob.serverAiStep` 1,300ms、`GoalSelector.tick` 964ms
  （canUse 276 / start 244）、`PathNavigation.tick` 152ms、`pushEntities` 1,460ms
  （其中 `Level.getEntities` 扫描 1,396ms）——合计 ≈2,900ms/240s ≈ **1.2% 墙钟**，
  且全部发生在 Opt-1 已放行的 1/4 刻内部，属现存节流未覆盖的增量。
- 伙伴 T2 车站（真机 180s）：`serverAiStep` 532ms，其中 `Villager.customServerAiStep` 472ms
  ——村民工作 AI 是车站场景的主要决策成本，Opt-2b 一并覆盖（serverAiStep 内联调用）。
- i211 对照（Opt-1 生效前）：`serverAiStep` 2,580ms / `pushEntities→getEntities` 1,416ms，
  与 j220 差值方向一致，确认计量稳定。

设计约束（吸取 fluid interval 同余教训）：
- `goal_throttle_skip` 默认 **3**（与 skipFactor=4 互素）：Opt-1 放行刻 `(gt+id)≡0 (mod 4)`
  中仍恰有 1/3 的刻 `(gt+id)≡0 (mod 3)` 执行决策——不会被同余全跳，也不会全跑。
- 只动 `serverAiStep`（决策）与 `pushEntities`（推挤扫描）；`travel/move`（运动积分）不动，
  远距实体位置连续性保持。
- 豁免面与 Opt-1 完全共享（Boss/Warden/骑乘/命名/发光/黑名单/48 格近场/客户端）。

---

## 第七轮证据：Opt-4（区域冻结）立项依据与边界（2027-01-02）

缘起：用户分享抖音短视频（2026-12-31 发布，"优化模组再添新将？冻结区块提升性能？"），
视频所涉模组 **Nobelium 尚未发布**（Modrinth 同名仅整合包、MC百科 0 收录、GitHub 无痕迹；
评论区接口被反爬拦截）。因此 Opt-4 不做第三方引入，按"冻结区块"**机制本身**自研实现。

与现存四层节流的关系（关键口径）：
- Opt-1/2/2b 是**自动、距离驱动、有损但无感**的降频：远场实体仍跑 1/skipFactor 刻。
- 冻结是**手动、区域驱动、显式停摆**：区内实体/Create BE 每刻 0 tick。
- 增量空间 = Opt-1 之后仍在跑的"无主区块 25% 实体刻 + 全部加工 BE 刻"。
  j220 牛场数据：放行刻内 serverAiStep+pushEntities+GoalSelector 合计 ≈460ms/240s，
  冻结可把圈内部分整段归零；但**总收益上界随圈选面积线性变化**，不承诺"翻倍"。
- 语义红线：这是"行为卸载"，不是"同行为更快"（feedback-metric-good-because-behavior-absent）。
  冻结农场=农场停产——只适合挂机/闲置区。CHANGELOG/HUD/速查表三处都写明。

否决/风险记录：
- 随机刻/计划刻不进 v1：NeoForge 21.1 无公开可取消随机刻事件（universal jar 扫描 0 命中），
  为它新增 vanilla mixin 的风险 > 收益（本项目 mixin 面只有 EntityFluid/Goal/Push/BE/Strut 等既有几处）。
- 火车链保护：车站 StationBlockEntity 等位于 `content.trains.*`，冻结区内**照常 tick**；
  实体侧骑乘/载具豁免与 Opt-1 共享。依据：v2.2.0 审计期间双端车站 profile 显示列车运转
  依赖站 BE 每刻交互，冻站=列车过站行为异常。
- 区域上限 16：谓词是线性扫描，16 区 ×（实体+BE）每刻成本可忽略；再大提示先清理。

无头 A/B 设计（fz1 轮）：
- 场景：y=100 石台 + 围墙 + 6 电机 153 轴（Speed ±16 读数验证通电）+ 300 牛
  （PersistenceRequired，防行为差异混入）；forceload 绝对坐标 -14,-6 → 14,46。
- 窗口：A1（仅 Opt-1）→ B（freeze rect -20,-10,20,50 覆盖全场）→ A2（clear 解冻）。
- 判据：① spark 父→子边 ServerLevel.tickChildren 下实体链毫秒 A→B 降幅；
  ② `Freeze=(ent=)` 计数增量 ≈ 300 × 2400 = 720,000 ±5%（行为缺席即 bug）；
  ③ A2 恢复 A1 水平（无残留冻结）；④ TPS 20.00 全程恒定。
- **实测回填（2027-01-03 定版）**：原计划本机无头 fz1 轮由伙伴实机 A-B-A 取代（质量更高：真客户端 +
  同母版零建造存档，120 远距生物 + 63 传动件 + 3 电机）。结果：全关基线 MSPT 6.00 → 默认 4.59 →
  冻结 4.23（较默认 −7.8%）→ 解冻 4.37；冻结实体 2,405.4/s（理论 2,400，吻合 99.8%）、
  冻结 BE 1,310.3/s（理论 1,320，吻合 99.3%）、解冻计数立即归零、`BE=skipped` 全程严格 0。
  判据①②③④全中；本机另以无头专用服务端 RCON 冒烟 18/18 补齐服务端面（伙伴环境为客户端单人）。
  本节由"设计"升级为**定版**。
