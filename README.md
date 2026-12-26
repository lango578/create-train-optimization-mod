# Create Train Optimization Mod (v2.0.0)

Create Train Neo 整合包专属稳定性与性能优化模组（NeoForge 1.21.1 / Java 21）。

## v2.0.0 核心改进与功能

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
