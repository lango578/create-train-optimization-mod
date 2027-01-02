# Create Train Optimization Mod (v2.5.0)

**Create Train Neo 整合包专属稳定性与性能优化模组**（NeoForge 1.21.1 / Java 21，MIT 许可）。

- **定位**：不改玩法、不重写引擎语义——只做"减少调用次数"的节流与真实崩溃防护；
  每一项优化都有毫秒级 A/B 实测背书（spark 父→子边口径），负结果如实公开（见 Opt-3）。
- **效果链**：Opt-1 实机 MSPT **−42.1%** → Opt-2 无头 ItemEntity **−81.0%** →
  Opt-2b pushEntities **−56%** → Opt-4 区域冻结较默认再 **−7.8%**（实机 A-B-A 定版）。
- **全功能命令化**：所有可调项均可用 `/ctopt` 命令即时修改并写盘，无需手改 toml。
- 下载：[GitHub Release](https://github.com/lango578/create-train-optimization-mod/releases/tag/v2.5.0)
  / Modrinth 搜索 `create-train-exclusive-optimization-engine`。

## 指令一览（v2.5.0）

> 别名 `/ctopt` 与 `/createtrain_opt` 等价；权限 2 = OP 或单人主机。改任何开关即时生效并写盘
> （`config/createtrain_optimization.toml`）。完整说明见 [docs/指令速查表.md](docs/指令速查表.md)。

| 命令 | 说明 |
| --- | --- |
| `/ctopt status` | 堆/GC + FPS/MSPT + 各节流计数（`Throttle=en/mixin(ticks,fluid,goal,push)`、`BE=en/mixin(skipped)`、`Freeze=(区数,ent,be)`） |
| `/ctopt bench` | 帧率基准导出 JSON（仅客户端，权限 2） |
| `/ctopt reload` | 从 toml 重载全部配置（实体/流体/AI/BE/冻结全量刷新） |
| `/ctopt hud toggle\|gpu\|position\|offset` | HUD 开关 / 显卡监控 / 位置 / 像素偏移（自动钳制屏内） |
| `/ctopt set strutCmeFix\|particleGuard\|particleSoftCap\|shadowCull\|shadowDistance\|particleCullDistance\|memoryWarn\|memoryPercent <值>` | 各功能开关与参数（范围钳制） |
| `/ctopt throttle status\|on\|off\|skip <2-20>\|distance <0-512>\|blacklist <csv>` | **Opt-1** 远距实体整刻节流（`distance 0`=不限距离） |
| `/ctopt items on\|off` | **Opt-2** 物品实体纳入节流 |
| `/ctopt fluid status\|on\|off\|interval <2-8>\|distance <0-512>` | **Opt-2** 远距流体降频（interval 须与 skip 互素） |
| `/ctopt goal status\|on\|off\|skip <2-8>` | **Opt-2b** 放行刻内 AI 决策+推挤降频 |
| `/ctopt be status\|on\|off\|skip <2-10>\|distance <0-512>\|whitelist <csv>` | **Opt-3**（实验，默认关）视觉 BE 降频，精确类名白名单 |
| `/ctopt freeze status\|on\|off` | **Opt-4** 区域冻结总开关与状态（区域清单+两类计数） |
| `/ctopt freeze here <半径1-32>` | 以玩家所在区块为中心圈正方形冻结区（需玩家执行） |
| `/ctopt freeze rect <x1> <z1> <x2> <z2>` | 圈矩形冻结区（方块角点可乱序；≤16 区、边长≤128 区块、±30M 钳制、去重） |
| `/ctopt freeze remove <序号> / clear` | 解冻指定区域 / 全部解冻（圈选记录保留） |

**装完快速验收**：`/ctopt status` 首行出现 `v2.5.0` → 远距放一群动物跑几分钟看 `ticks/fluid/goal`
计数增长 → 逐项 `off` 再 `status` 确认对应计数停增（每项生效的实证方法）。

## 功能演进（v2.0.0 → v2.5.0）

1. **修复 v1.x 的严重缺陷**：
   - 修复 `neoforge.mods.toml` 遗漏 `[[mixins]]` 注册导致 Mixin 从未生效的问题。
   - 移除无实际作用的空 Mixin（`ChunkIOAsyncSaverMixin`、`ConcurrentChunkLoaderMixin`、`MultithreadedEntityTickerMixin`）、指向不存在类的 `SablePhysicsThreadSafetyMixin` 以及在 24 核机器上空转 66 个线程的假线程池 `SafeThreadPoolManager`。
   - 彻底移除渲染线程每秒同步执行 Windows PDH/JNA 查询与写入 `createtrain_debug.log` 导致的 1Hz 微卡顿和磁盘膨胀；改由单个最低优先级守护线程异步采样，并修复双显卡笔记本显存读取硬编码 `0000` 键导致匹配错误适配器的问题。
2. **真实稳定性修复**：
   - **Struts CME 防崩溃修复**（`StrutBlockEntityCmeFixMixin`）：对 `struts` 模组 `StrutBlockEntity.tick()` 中边遍历 `HashSet` 边 `removeConnection` 触发的 `ConcurrentModificationException` 服务端崩溃进行安全快照迭代防护。
   - **Create/Registrate 并发启动重复注册防护**（`ClientExtensionsDuplicateGuardMixin`）：拦截 NeoForge 并发加载时偶发的同类 `IClientBlockExtensions` 重复注册崩溃（如 `create:belt` 的 `BeltBlock$RenderProperties` 竞态崩溃），不同模组间的真实冲突仍正常报错。
3. **无玩法损失的真实帧率保护**：
   - **距离感知自适应粒子突发限流**（`ParticleBurstGuardMixin`）：粒子数低于软上限时完全不干预；爆发时仅优先裁剪远距粒子，近处战斗、魔法与机械动力粒子完整保留。
   - **远距实体平面阴影剔除**（`FarEntityShadowCullMixin`）：跳过超过设定距离（默认 32 格）的亚像素级原版平面阴影绘制，从不裁剪玩家阴影。
4. **零分配帧时间遥测与轻量化 HUD**：
   - 基于 300 帧环形缓冲区实时统计平均 FPS、1% Low、0.1% Low、p95/p99 帧耗时与单人内建服务端 MSPT。
   - 明确区分展示 **JVM 堆内存压力**（支持 8GB 内存高压力预警）与系统物理内存、GC 次数/总耗时。
   - 支持 `-Dcreatetrain.bench.out=<path>` 基准测试 JSON 自动导出与 `/ctopt status|bench|hud|set|reload` 指令。

按 `O` 打开配置界面（也可使用 `/ctopt` 或 `/createtrain_opt` 命令调整）。

5. **Opt-1 远距被动实体 AI 节流**（v2.1 线新增，纯事件零 mixin）：
   - `EntityTickEvent.Pre`（NeoForge 公开可取消事件）固定相位：每 4 刻只放行 1 刻，
     仅作用于"距最近玩家 >48 格、非骑乘/被骑乘、未命名、非投射物、不在黑名单 mod 命名空间"的 Mob。
   - 与 Sable/Lithium/C2ME 已重写的物理链完全正交（不新增任何 hook）。
   - **实机 A/B（官方 8.3.0 双端 227 mod，290 牛场，玩家站立 55-75 格）**：
     MSPT 中位 **11.72 → 6.78 ms（−42.1%）**；Mob.tick −59.2%；TPS 全程 20.00；
     监听器自身成本 0.16%。同实体数（589）对照窗 −37.2%。
   - 配置 4 键（`entity_throttle_enabled/skip_factor/distance/blacklist`）、
     `/ctopt throttle status|on|off|skip|distance|blacklist`、HUD 实时取消计数。

6. **Opt-2 远距流体降频 + 物品实体节流**（v2.2.0 新增）：
   - **流体降频**（`EntityFluidThrottleMixin`，本模组首个 vanilla 目标注入）：
     `Entity.updateInWaterStateAndDoFluidPushing` 按 `(gameTime + entityId) % interval` 相位执行（默认 `interval = 3`，与 `skip_factor = 4` 互素，避免相位同余空转），
     其余刻跳过并保持当前 `isInWater()` 状态。玩家、投射物、Boss（`c:bosses` / Warden）、船/矿车、骑乘、命名/发光及黑名单命名空间实体永不生效。
   - **物品实体节流**：ItemEntity 每刻做 2 次流体检查（自身 tick + baseTick），且不属于 Mob；
     现与 Opt-1 共享距离/黑名单/相位闸门。已知副作用：远距物品 Age 减速（×N），近处拾取不受影响。
   - **无头服务端 A/B（同场 288 牛 + 288 物品实体 + forceload，240s 双轮 TPS 20.00）**：
     ItemEntity.tick 链 **−81.0%**（24,896 → 4,740 ms）；EntityTickList.forEach **−51.8%**；
     平均 tickServer **14.35 → 10.46 ms（−27.1%）**。
   - 配置 4 键（`throttle_items_enabled` / `fluid_throttle_enabled/interval/distance`）、
     `/ctopt throttle|items|fluid` 指令、O 键 GUI 开关与 HUD "流体(n)" 实时计数。


7. **Opt-3 方块实体 tick 降频**（v2.3.0 新增，**实验特性，默认关闭**）：
   - `SmartBlockEntityTickerThrottleMixin` 在 Create BE tick 包装器入口按相位跳过白名单方块实体整刻；
     白名单为**精确类名**（包壳轴/裸轴/支架/齿轮半轴/转速表/应力表五类视觉件），
     加工件（磨粉机/搅拌器/粉碎机/鼓风机等）结构上不可能被命中。
   - 实测负结果（如实公开）：无头同场 153 根通电旋转轴（`Speed=±16.0f` 三点读数验证）全窗
     `tickBlockEntities` 仅 **104 ms/120s（≈0.27µs/BE·刻）**——视觉动力 BE 本身免费，收益接近零；
     动力场景中真正的重 BE 是加工件，属本模组红线永不节流。因此默认 `false`，
     仅在数千视觉 BE 的超大工厂手动开启（`/ctopt be on`，HUD/GUI/配置齐全，随时可关）。
   - 配套产物：命令树运行面回归门（`/ctopt be|throttle|items|fluid status` 根层可达实测通过）、
     mixin 活性回显（`mixin=true`）与 A-B-A 计数冻结因果对，均入 docs/CHANGELOG。

8. **Opt-2b 远距 Mob 决策二级降频**（v2.4.0 新增，默认开启）：
   - `MobGoalThrottleMixin`（`Mob.serverAiStep`）+ `LivingEntityPushThrottleMixin`（`pushEntities`）：
     在 Opt-1 放行刻内部按 `(gameTime + entityId) % goal_throttle_skip`（默认 3，与 4 互素防同余空转）
     执行 AI 决策与推挤扫描；移动不受影响，Boss/Warden/村民以外豁免面与 Opt-1 共享。
   - 无头同场 A/B（同 jar 开关对照，TPS 恒 20）：pushEntities **−56%**、serverAiStep **−29%**、
     GoalSelector.tick −27%；目标链 800 → 460 ms/240s。真机预期 +0.1~0.25% 墙钟，零玩法吞吐影响。
   - `/ctopt goal status|on|off|skip`、配置 2 键、HUD"目标(n)"；`/ctopt status` 的 BE 字段
     同时打印开关与 mixin 状态（按游戏内验证反馈修正口径）。
9. **Opt-4 区域冻结**（v2.5.0 新增，默认启用但空区域=零开销）：
   - `/ctopt freeze here <半径1-32> | rect <x1> <z1> <x2> <z2> | remove | clear | on | off | status`：
     手动圈定矩形区块（上限 16 区、单区边长 ≤128 区块、坐标钳制 ±30,000,000），区内
     Mob/物品实体**每刻整刻取消**、Create 系 Smart BE 全部停摆——"行为卸载"型，只应圈选闲置区域。
   - 硬豁免：骑乘/被骑乘（含 `isVehicle()` 坐骑本体）、命名、发光、Boss/Warden、黑名单命名空间实体；
     `com.simibubi.create.content.trains.*` 车站/轨道 BE 永不冻（火车运转链保护）。
   - 区域写盘持久化（`freeze_areas`，分号分隔字段——维度 ID 自带冒号）；旁观者不计入保护距离。
   - 已知边界：随机刻与红石计划刻不覆盖（NeoForge 21.1 无公开可取消事件，不为此新增 vanilla mixin）。
   - 实机 A-B-A（120 远距生物 + 63 传动件 + 3 电机，同母版零建造）：MSPT 默认 4.59 → 冻结 **4.23**
     （较全关基线 −29.5%，较默认再 **−7.8%**）；冻结速率对账吻合 99.8%（实体）/ 99.3%（BE），
     解冻零残留。详见 docs/PERF_FINDINGS.md 第七轮与 CHANGELOG [2.5.0]。

## 安装与回滚

- **安装**：把 `createtrain_optimization-2.5.0-1.21.1.jar` 放入整合包 `mods/`（NeoForge 1.21.1，Java 21+）。
- **校验**：SHA-256 `241445187AF260F4842509FEB9E8211E4F3F72F3CC82F2AD4B82D33A252031E5`（87,445 字节）。
- **回滚**：删除本 jar 放回上一版即可；配置键向后兼容（未知键自动忽略）。
