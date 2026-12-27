# 已知限制与历史问题说明（v2.2.0）

## 1. 当前版本的已知权衡与注意事项

1. **Opt-2 远距掉落物 Age 同步减速**：
   - 当 `throttle_items_enabled = true`（默认开启）时，距离玩家超过 `entity_throttle_distance`（默认 48 格）且处于强加载区块内的掉落物，其 tick 频率降至 `1 / entity_throttle_skip_factor`（默认 1/4），因此原版 5 分钟自然消失计时也会相应延长约 4 倍。
   - 玩家靠近 48 格内后立即恢复 100% 原速 tick，拾取与合并无任何延迟；如需关闭可执行 `/ctopt items off`。
2. **Opt-2 远距实体流体状态延迟**：
   - 距离玩家超过 `fluid_throttle_distance`（默认 32 格）的非豁免实体，其流体接触/水流推动每 `fluid_throttle_interval`（默认 3）刻检测一次，出入水判定最多延迟 2 刻（0.1 秒）。
   - 玩家、投射物、Boss、船、矿车、骑乘实体、命名/发光实体与黑名单命名空间均完全豁免。
3. **配置文件格式**：
   - `config/createtrain_optimization.toml` 采用轻量化单层 `key = value` 读写与原子替换，每次保存会按固定顺序重写文件（不会保留手写注释）。
4. **Windows PDH GPU 监控**：
   - `show_gpu` 默认关闭；开启后在异步守护线程按当前活跃 OpenGL 渲染器匹配适配器显存，非 Windows 平台自动降级仅显示显卡名称。

## 2. 已在 v2.0.0–v2.2.0 彻底解决的 v1.x 历史问题

- ~~v1.x `neoforge.mods.toml` 缺失 `[[mixins]]` 导致 Mixin 全部不生效~~ → v2.0.0 起已正式注册并经实机验证。
- ~~v1.x 空壳并发区块/实体 Mixin 与 42–66 空转线程假线程池~~ → v2.0.0 起已彻底移除，改为真实防崩溃 Mixin + 纯事件正交节流。
- ~~v1.x 渲染线程同步执行 PDH/写日志造成 1Hz 卡顿~~ → v2.0.0 起全部迁移至异步低优先级守护线程与无锁快照。
- ~~v2.1.0 节流相位反转、v2.2.0 早期草案命令树括号错位 / `distance=0` 逻辑反转 / `fluidInterval=2` 与 `skipFactor=4` 同余 / `touhoulittlemaid` 拼写错~~ → 均已在 v2.2.0 定版前修复并验证。
