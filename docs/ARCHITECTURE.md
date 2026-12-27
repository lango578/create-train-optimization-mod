# 架构说明（v2.2.0）

## 1. 代码结构

```
src/main/java/com/createtrain/optimization/
├── CreateTrainOptimizationMod.java          # @Mod 入口：配置加载、事件与客户端子系统注册
├── client/KeyInputHandler.java              # O 键 KeyMapping 与设置界面触发
├── command/OptCommands.java                 # /createtrain_opt 与 /ctopt 命令树
├── config/ModConfig.java                    # 全 volatile 配置字段 + 单锁 + 原子写盘
├── entity/EntityThrottleHandler.java        # Opt-1 远距实体/物品节流 + Opt-2 流体降频门卫
├── gui/PerformanceConfigScreen.java         # O 键配置界面（HUD + 全部真实优化开关）
├── hud/PerformanceHudOverlay.java           # 零磁盘 I/O、零同步阻塞渲染线程 HUD
├── mixin/
│   ├── StrutBlockEntityCmeFixMixin.java     # [双端] Struts tick CME 防崩溃快照迭代
│   ├── EntityFluidThrottleMixin.java        # [双端] Opt-2 远距实体流体更新降频
│   ├── ClientExtensionsDuplicateGuardMixin.java # [客户端] 并发启动同类 RenderProperties 重复注册防护
│   ├── ParticleBurstGuardMixin.java         # [客户端] 距离感知自适应粒子突发限流
│   └── FarEntityShadowCullMixin.java        # [客户端] 远距实体平面阴影剔除
├── monitor/
│   ├── AsyncHardwareMonitor.java            # 单低优先级守护线程异步采样 CPU/堆/系统内存/GC/GPU
│   └── FrameTelemetryTracker.java           # 300 帧零分配环形缓冲 FPS/1%Low/0.1%Low/MSPT 与 JSON 导出
└── runtime/OptimizationStats.java           # AtomicLong 真实优化运行时计数器

src/main/resources/
├── META-INF/neoforge.mods.toml              # 模组元数据（含 [[mixins]] 显式注册）
├── createtrain_optimization.mixins.json     # 5 个已启用 Mixin（2 公共 + 3 客户端）
└── assets/createtrain_optimization/lang/{en_us,zh_cn}.json
```

## 2. 设计原则

1. **与现有底层优化正交**：不与 Sable/Lithium/C2ME 争抢物理/区块核心方法，通过公开事件 `EntityTickEvent.Pre` 与安全的头部早退（`Entity.updateInWaterStateAndDoFluidPushing`）减少调用次数。
2. **零渲染线程阻塞**：所有 MXBean、GC 与 Windows PDH 采样全部放入单个最低优先级守护线程 `AsyncHardwareMonitor`，HUD 渲染仅读取无锁快照对象。
3. **无玩法破坏**：所有节流与剔除均带有距离保护、玩家/Boss/投射物/船/矿车/命名/发光实体硬豁免，以及覆盖机械动力、车万女仆、TaCZ、新生魔艺、灾变、龙骑等大型模组的默认命名空间黑名单。
