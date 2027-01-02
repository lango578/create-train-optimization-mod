package com.createtrain.optimization.command;

import com.createtrain.optimization.blockentity.BlockEntityThrottleHandler;
import com.createtrain.optimization.chunk.ChunkFreezeHandler;
import com.createtrain.optimization.config.ModConfig;
import com.createtrain.optimization.entity.EntityThrottleHandler;
import com.createtrain.optimization.runtime.OptimizationStats;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.BoolArgumentType;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.fml.loading.FMLEnvironment;

import java.util.Locale;

public final class OptCommands {
    private OptCommands() {}

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(buildRoot("createtrain_opt"));
        dispatcher.register(buildRoot("ctopt"));
    }

    private static LiteralArgumentBuilder<CommandSourceStack> buildRoot(String name) {
        return Commands.literal(name)
                .then(Commands.literal("status").executes(c -> status(c.getSource())))
                .then(Commands.literal("bench").requires(s -> s.hasPermission(2)).executes(c -> bench(c.getSource())))
                .then(Commands.literal("reload").requires(s -> s.hasPermission(2)).executes(c -> reload(c.getSource())))
                .then(Commands.literal("hud").requires(s -> s.hasPermission(2))
                        .then(Commands.literal("toggle").then(Commands.argument("enabled", BoolArgumentType.bool())
                                .executes(c -> hudToggle(c.getSource(), BoolArgumentType.getBool(c, "enabled")))))
                        .then(Commands.literal("gpu").then(Commands.argument("enabled", BoolArgumentType.bool())
                                .executes(c -> hudGpu(c.getSource(), BoolArgumentType.getBool(c, "enabled")))))
                        .then(Commands.literal("position").then(Commands.argument("position", StringArgumentType.word())
                                .executes(c -> hudPosition(c.getSource(), StringArgumentType.getString(c, "position")))))
                        .then(Commands.literal("offset").then(Commands.argument("x", IntegerArgumentType.integer(0, 1000))
                                .then(Commands.argument("y", IntegerArgumentType.integer(0, 1000))
                                        .executes(c -> hudOffset(c.getSource(),
                                                IntegerArgumentType.getInteger(c, "x"),
                                                IntegerArgumentType.getInteger(c, "y")))))))
                .then(Commands.literal("set").requires(s -> s.hasPermission(2))
                        .then(Commands.literal("strutCmeFix").then(Commands.argument("enabled", BoolArgumentType.bool())
                                .executes(c -> setStrutFix(c.getSource(), BoolArgumentType.getBool(c, "enabled")))))
                        .then(Commands.literal("particleGuard").then(Commands.argument("enabled", BoolArgumentType.bool())
                                .executes(c -> setParticleGuard(c.getSource(), BoolArgumentType.getBool(c, "enabled")))))
                        .then(Commands.literal("particleSoftCap").then(Commands.argument("cap", IntegerArgumentType.integer(500, 12000))
                                .executes(c -> setParticleCap(c.getSource(), IntegerArgumentType.getInteger(c, "cap")))))
                        .then(Commands.literal("shadowCull").then(Commands.argument("enabled", BoolArgumentType.bool())
                                .executes(c -> setShadowCull(c.getSource(), BoolArgumentType.getBool(c, "enabled")))))
                        .then(Commands.literal("shadowDistance").then(Commands.argument("blocks", IntegerArgumentType.integer(8, 96))
                                .executes(c -> setShadowDist(c.getSource(), IntegerArgumentType.getInteger(c, "blocks")))))
                        .then(Commands.literal("particleCullDistance").then(Commands.argument("blocks", IntegerArgumentType.integer(12, 128))
                                .executes(c -> setParticleCull(c.getSource(), IntegerArgumentType.getInteger(c, "blocks")))))
                        .then(Commands.literal("memoryWarn").then(Commands.argument("enabled", BoolArgumentType.bool())
                                .executes(c -> setMemoryWarn(c.getSource(), BoolArgumentType.getBool(c, "enabled")))))
                        .then(Commands.literal("memoryPercent").then(Commands.argument("pct", IntegerArgumentType.integer(60, 98))
                                .executes(c -> setMemoryPct(c.getSource(), IntegerArgumentType.getInteger(c, "pct"))))))
                .then(Commands.literal("throttle").requires(s -> s.hasPermission(2))
                        .then(Commands.literal("status").executes(c -> throttle(c.getSource(), null, null, null, null)))
                        .then(Commands.literal("on").executes(c -> throttle(c.getSource(), Boolean.TRUE, null, null, null)))
                        .then(Commands.literal("off").executes(c -> throttle(c.getSource(), Boolean.FALSE, null, null, null)))
                        .then(Commands.literal("skip").then(Commands.argument("n", IntegerArgumentType.integer(2, 20))
                                .executes(c -> throttle(c.getSource(), null, IntegerArgumentType.getInteger(c, "n"), null, null))))
                        .then(Commands.literal("distance").then(Commands.argument("blocks", IntegerArgumentType.integer(0, 512))
                                .executes(c -> throttle(c.getSource(), null, null, IntegerArgumentType.getInteger(c, "blocks"), null))))
                        .then(Commands.literal("blacklist").then(Commands.argument("csv", StringArgumentType.greedyString())
                                .executes(c -> throttle(c.getSource(), null, null, null, StringArgumentType.getString(c, "csv"))))))
                .then(Commands.literal("items").requires(s -> s.hasPermission(2))
                        .then(Commands.literal("on").executes(c -> items(c.getSource(), Boolean.TRUE)))
                        .then(Commands.literal("off").executes(c -> items(c.getSource(), Boolean.FALSE))))
                .then(Commands.literal("fluid").requires(s -> s.hasPermission(2))
                        .then(Commands.literal("status").executes(c -> fluid(c.getSource(), null, null, null)))
                        .then(Commands.literal("on").executes(c -> fluid(c.getSource(), Boolean.TRUE, null, null)))
                        .then(Commands.literal("off").executes(c -> fluid(c.getSource(), Boolean.FALSE, null, null)))
                        .then(Commands.literal("interval").then(Commands.argument("n", IntegerArgumentType.integer(2, 8))
                                .executes(c -> fluid(c.getSource(), null, IntegerArgumentType.getInteger(c, "n"), null))))
                        .then(Commands.literal("distance").then(Commands.argument("blocks", IntegerArgumentType.integer(0, 512))
                                .executes(c -> fluid(c.getSource(), null, null, IntegerArgumentType.getInteger(c, "blocks"))))))
                .then(Commands.literal("goal").requires(s -> s.hasPermission(2))
                        .then(Commands.literal("status").executes(c -> goal(c.getSource(), null, null)))
                        .then(Commands.literal("on").executes(c -> goal(c.getSource(), Boolean.TRUE, null)))
                        .then(Commands.literal("off").executes(c -> goal(c.getSource(), Boolean.FALSE, null)))
                        .then(Commands.literal("skip").then(Commands.argument("n", IntegerArgumentType.integer(2, 8))
                                .executes(c -> goal(c.getSource(), null, IntegerArgumentType.getInteger(c, "n"))))))
                .then(Commands.literal("be").requires(s -> s.hasPermission(2))
                        .then(Commands.literal("status").executes(c -> beBlockEntity(c.getSource(), null, null, null, null)))
                        .then(Commands.literal("on").executes(c -> beBlockEntity(c.getSource(), Boolean.TRUE, null, null, null)))
                        .then(Commands.literal("off").executes(c -> beBlockEntity(c.getSource(), Boolean.FALSE, null, null, null)))
                        .then(Commands.literal("skip").then(Commands.argument("n", IntegerArgumentType.integer(2, 10))
                                .executes(c -> beBlockEntity(c.getSource(), null, IntegerArgumentType.getInteger(c, "n"), null, null))))
                        .then(Commands.literal("distance").then(Commands.argument("blocks", IntegerArgumentType.integer(0, 512))
                                .executes(c -> beBlockEntity(c.getSource(), null, null, IntegerArgumentType.getInteger(c, "blocks"), null))))
                        .then(Commands.literal("whitelist").then(Commands.argument("csv", StringArgumentType.greedyString())
                                .executes(c -> beBlockEntity(c.getSource(), null, null, null, StringArgumentType.getString(c, "csv"))))))
                .then(Commands.literal("freeze").requires(s -> s.hasPermission(2))
                        .then(Commands.literal("status").executes(c -> freezeStatus(c.getSource())))
                        .then(Commands.literal("on").executes(c -> freezeToggle(c.getSource(), true)))
                        .then(Commands.literal("off").executes(c -> freezeToggle(c.getSource(), false)))
                        .then(Commands.literal("here").then(Commands.argument("radius", IntegerArgumentType.integer(1, 32))
                                .executes(c -> freezeHere(c.getSource(), IntegerArgumentType.getInteger(c, "radius")))))
                        .then(Commands.literal("rect").then(Commands.argument("x1", IntegerArgumentType.integer())
                                .then(Commands.argument("z1", IntegerArgumentType.integer())
                                .then(Commands.argument("x2", IntegerArgumentType.integer())
                                .then(Commands.argument("z2", IntegerArgumentType.integer())
                                        .executes(c -> freezeRect(c.getSource(),
                                                IntegerArgumentType.getInteger(c, "x1"), IntegerArgumentType.getInteger(c, "z1"),
                                                IntegerArgumentType.getInteger(c, "x2"), IntegerArgumentType.getInteger(c, "z2"))))))))
                        .then(Commands.literal("remove").then(Commands.argument("index", IntegerArgumentType.integer(1, ChunkFreezeHandler.MAX_AREAS))
                                .executes(c -> freezeRemove(c.getSource(), IntegerArgumentType.getInteger(c, "index")))))
                        .then(Commands.literal("clear").executes(c -> freezeClear(c.getSource()))));
    }

    private static void send(CommandSourceStack s, String text) {
        s.sendSuccess(() -> Component.literal(text), false);
    }

    private static int throttle(CommandSourceStack s, Boolean enabled, Integer skip, Integer distance, String blacklist) {
        if (enabled != null) ModConfig.entityThrottleEnabled = enabled;
        if (skip != null) ModConfig.entityThrottleSkipFactor = skip;
        if (distance != null) ModConfig.entityThrottleDistance = distance;
        if (blacklist != null) ModConfig.entityThrottleBlacklist = blacklist.replaceAll("\\s", "");
        ModConfig.saveConfig();
        EntityThrottleHandler.refreshFromConfig();
        send(s, "[CreateTrain] 实体节流: " + (ModConfig.entityThrottleEnabled ? "开" : "关")
                + " | skip=" + ModConfig.entityThrottleSkipFactor
                + " | dist=" + ModConfig.entityThrottleDistance
                + " | 已取消 tick 数=" + OptimizationStats.getTicksThrottled() + "（配置已写盘）");
        return 1;
    }

    private static int goal(CommandSourceStack s, Boolean enabled, Integer skip) {
        if (enabled != null) ModConfig.goalThrottleEnabled = enabled;
        if (skip != null) ModConfig.goalThrottleSkip = skip;
        ModConfig.saveConfig();
        EntityThrottleHandler.refreshFromConfig();
        send(s, "[CreateTrain] Goal/Push 二级降频(Opt-2b): " + (ModConfig.goalThrottleEnabled ? "开" : "关")
                + " | skip=" + ModConfig.goalThrottleSkip
                + " | 距离/黑名单与实体节流共享 | 已跳过 AI=" + OptimizationStats.getGoalStepsSkipped()
                + ", 推挤=" + OptimizationStats.getPushStepsSkipped() + "（配置已写盘）");
        return 1;
    }

    private static int beBlockEntity(CommandSourceStack s, Boolean enabled, Integer skip, Integer distance, String whitelist) {
        if (enabled != null) ModConfig.beThrottleEnabled = enabled;
        if (skip != null) ModConfig.beThrottleSkip = skip;
        if (distance != null) ModConfig.beThrottleDistance = distance;
        if (whitelist != null && !whitelist.isBlank()) {
            ModConfig.beThrottleWhitelist = whitelist.replaceAll("\\s", "");
        }
        ModConfig.saveConfig();
        BlockEntityThrottleHandler.refreshFromConfig();
        send(s, "[CreateTrain] 方块实体节流(Opt-3): " + (ModConfig.beThrottleEnabled ? "开" : "关")
                + " | skip=" + ModConfig.beThrottleSkip
                + " | dist=" + ModConfig.beThrottleDistance
                + " | mixin=" + BlockEntityThrottleHandler.isFullyActive()
                + " | 已跳过 BE tick=" + OptimizationStats.getBlockEntitiesSkipped() + "（配置已写盘）");
        return 1;
    }

    private static int status(CommandSourceStack s) {
        Runtime rt = Runtime.getRuntime();
        long heapUsed = (rt.totalMemory() - rt.freeMemory()) / 1048576L;
        long heapMax = rt.maxMemory() / 1048576L;
        send(s, String.format(Locale.ROOT,
                "[CreateTrain v2.5.0] Heap=%d/%dMB | StrutsFix=%s(protected=%d) | ParticleGuard=%s(active=%d,guarded=%d) | ShadowCull=%s(%.0fm,culled=%d) | Throttle=en:%s,mixin:%s(ticks=%d,fluid=%d,goal=%d,push=%d) | BE=en:%s,mixin:%s(skipped=%d) | Freeze=%s(%d区,ent=%d,be=%d)",
                heapUsed, heapMax,
                ModConfig.enableStrutCmeFix, OptimizationStats.getStrutTicksProtected(),
                ModConfig.enableParticleBurstGuard, OptimizationStats.getLastActiveParticleCount(), OptimizationStats.getParticlesGuarded(),
                ModConfig.enableFarShadowCull, ModConfig.shadowCullDistance, OptimizationStats.getShadowsCulled(),
                ModConfig.entityThrottleEnabled, EntityThrottleHandler.isFullyActive(),
                OptimizationStats.getTicksThrottled(), OptimizationStats.getFluidUpdatesThrottled(),
                OptimizationStats.getGoalStepsSkipped(), OptimizationStats.getPushStepsSkipped(),
                ModConfig.beThrottleEnabled, BlockEntityThrottleHandler.isFullyActive(),
                OptimizationStats.getBlockEntitiesSkipped(),
                ChunkFreezeHandler.isActive(), ChunkFreezeHandler.areaCount(),
                OptimizationStats.getFrozenEntitiesSkipped(), OptimizationStats.getFrozenBeSkipped()));
        if (FMLEnvironment.dist == Dist.CLIENT) {
            com.createtrain.optimization.client.ClientHooks.sendClientStatus(msg -> send(s, msg));
        }
        return 1;
    }

    private static int bench(CommandSourceStack s) {
        if (FMLEnvironment.dist != Dist.CLIENT) {
            send(s, "[CreateTrain] /ctopt bench 仅支持客户端帧率采集。");
            return 0;
        }
        return com.createtrain.optimization.client.ClientHooks.runClientBench(msg -> send(s, msg));
    }

    private static int reload(CommandSourceStack s) {
        ModConfig.reloadConfig();
        EntityThrottleHandler.refreshFromConfig();
        BlockEntityThrottleHandler.refreshFromConfig();
        ChunkFreezeHandler.refreshFromConfig();
        send(s, "[CreateTrain] 配置已重新加载（实体/流体/AI、BE 节流与冻结区已全部刷新）。");
        return 1;
    }

    private static int freezeStatus(CommandSourceStack s) {
        send(s, "[CreateTrain] 区域冻结: " + (ModConfig.freezeEnabled ? "开" : "关")
                + " | 区域数=" + ChunkFreezeHandler.areaCount()
                + " | 已冻结实体tick=" + OptimizationStats.getFrozenEntitiesSkipped()
                + " | 已冻结BE tick=" + OptimizationStats.getFrozenBeSkipped());
        for (String line : ChunkFreezeHandler.describe()) {
            send(s, "  " + line);
        }
        return 1;
    }

    private static int freezeToggle(CommandSourceStack s, boolean on) {
        ModConfig.freezeEnabled = on;
        ModConfig.saveConfig();
        ChunkFreezeHandler.refreshFromConfig();
        send(s, "[CreateTrain] 区域冻结总开关=" + (on ? "开" : "关")
                + "（关=解冻但保留圈选记录，" + ChunkFreezeHandler.areaCount() + " 个区域）");
        return 1;
    }

    private static int freezeHere(CommandSourceStack s, int radius) {
        Entity self = s.getEntity();
        if (self == null) {
            send(s, "!freeze here 需要玩家执行；控制台请用 /ctopt freeze rect");
            return 0;
        }
        long cx = self.getBlockX() >> 4;
        long cz = self.getBlockZ() >> 4;
        int minX = (int) Math.max(-ChunkFreezeHandler.MAX_BLOCK_COORD, (cx - radius) << 4);
        int minZ = (int) Math.max(-ChunkFreezeHandler.MAX_BLOCK_COORD, (cz - radius) << 4);
        int maxX = (int) Math.min(ChunkFreezeHandler.MAX_BLOCK_COORD, ((cx + radius) << 4) + 15L);
        int maxZ = (int) Math.min(ChunkFreezeHandler.MAX_BLOCK_COORD, ((cz + radius) << 4) + 15L);
        String r = ChunkFreezeHandler.addArea(
                self.level().dimension().location().toString(),
                minX, minZ, maxX, maxZ);
        send(s, r.startsWith("!") ? r : "[CreateTrain] 已冻结（半径 " + radius + " 区块）: " + r);
        return r.startsWith("!") ? 0 : 1;
    }

    private static int freezeRect(CommandSourceStack s, int x1, int z1, int x2, int z2) {
        String dim = s.getLevel().dimension().location().toString();
        String r = ChunkFreezeHandler.addArea(dim, x1, z1, x2, z2);
        send(s, r.startsWith("!") ? r : "[CreateTrain] 已冻结: " + r);
        return r.startsWith("!") ? 0 : 1;
    }

    private static int freezeRemove(CommandSourceStack s, int index) {
        if (ChunkFreezeHandler.removeArea(index)) {
            send(s, "[CreateTrain] 已移除区域 [" + index + "] 并解冻（剩余 "
                    + ChunkFreezeHandler.areaCount() + " 个）");
            return 1;
        }
        send(s, "!序号超出范围（1.." + ChunkFreezeHandler.areaCount() + "）");
        return 0;
    }

    private static int freezeClear(CommandSourceStack s) {
        ChunkFreezeHandler.clear();
        send(s, "[CreateTrain] 已清空全部冻结区域（全部解冻）");
        return 1;
    }

    private static int items(CommandSourceStack s, Boolean enabled) {
        if (enabled != null) ModConfig.throttleItemsEnabled = enabled;
        ModConfig.saveConfig();
        EntityThrottleHandler.refreshFromConfig();
        send(s, "[CreateTrain] 物品实体远距节流=" + ModConfig.throttleItemsEnabled
                + " | 已取消 tick 数=" + OptimizationStats.getTicksThrottled() + "（配置已写盘）");
        return 1;
    }

    private static int fluid(CommandSourceStack s, Boolean enabled, Integer interval, Integer distance) {
        if (enabled != null) ModConfig.fluidThrottleEnabled = enabled;
        if (interval != null) ModConfig.fluidThrottleInterval = interval;
        if (distance != null) ModConfig.fluidThrottleDistance = distance;
        ModConfig.saveConfig();
        EntityThrottleHandler.refreshFromConfig();
        send(s, "[CreateTrain] 流体降频: " + (ModConfig.fluidThrottleEnabled ? "开" : "关")
                + " | interval=" + ModConfig.fluidThrottleInterval
                + " | dist=" + ModConfig.fluidThrottleDistance
                + " | 已跳过流体更新=" + OptimizationStats.getFluidUpdatesThrottled() + "（配置已写盘）");
        return 1;
    }

    private static int hudToggle(CommandSourceStack s, boolean value) {
        ModConfig.enableHud = value;
        ModConfig.saveConfig();
        send(s, "[CreateTrain] HUD 已" + (value ? "开启" : "关闭") + "。");
        return 1;
    }

    private static int hudGpu(CommandSourceStack s, boolean value) {
        ModConfig.showGpu = value;
        ModConfig.saveConfig();
        send(s, "[CreateTrain] 异步显卡/显存监控已" + (value ? "开启" : "关闭") + "。");
        return 1;
    }

    private static int hudPosition(CommandSourceStack s, String value) {
        if (!ModConfig.isValidHudPosition(value)) {
            send(s, "[CreateTrain] 位置只能是 top_left、top_right、bottom_left 或 bottom_right。");
            return 0;
        }
        ModConfig.hudPosition = value.toLowerCase();
        ModConfig.saveConfig();
        send(s, "[CreateTrain] HUD 位置已设为 " + ModConfig.hudPosition + "。");
        return 1;
    }

    private static int hudOffset(CommandSourceStack s, int x, int y) {
        ModConfig.hudXOffset = x;
        ModConfig.hudYOffset = y;
        ModConfig.saveConfig();
        send(s, "[CreateTrain] HUD 偏移已设为 (" + x + ", " + y + ")。");
        return 1;
    }

    private static int setStrutFix(CommandSourceStack s, boolean value) {
        ModConfig.enableStrutCmeFix = value;
        ModConfig.saveConfig();
        send(s, "[CreateTrain] Struts 崩溃修复=" + value);
        return 1;
    }

    private static int setParticleGuard(CommandSourceStack s, boolean value) {
        ModConfig.enableParticleBurstGuard = value;
        ModConfig.saveConfig();
        send(s, "[CreateTrain] 粒子突发限流=" + value);
        return 1;
    }

    private static int setParticleCap(CommandSourceStack s, int cap) {
        ModConfig.particleSoftCap = cap;
        ModConfig.particleHardCap = Math.max(cap + 1500, 4500);
        ModConfig.saveConfig();
        send(s, "[CreateTrain] 粒子软上限=" + ModConfig.particleSoftCap + ", 硬上限=" + ModConfig.particleHardCap);
        return 1;
    }

    private static int setShadowCull(CommandSourceStack s, boolean value) {
        ModConfig.enableFarShadowCull = value;
        ModConfig.saveConfig();
        send(s, "[CreateTrain] 远距实体阴影剔除=" + value);
        return 1;
    }

    private static int setParticleCull(CommandSourceStack s, int blocks) {
        ModConfig.particleCullDistance = blocks;
        ModConfig.saveConfig();
        send(s, "[CreateTrain] 粒子剔除距离=" + ModConfig.particleCullDistance + " 格（软上限外爆发粒子仅裁此距离之外）");
        return 1;
    }

    private static int setMemoryWarn(CommandSourceStack s, boolean enabled) {
        ModConfig.showMemoryWarning = enabled;
        ModConfig.saveConfig();
        send(s, "[CreateTrain] 内存压力预警=" + enabled);
        return 1;
    }

    private static int setMemoryPct(CommandSourceStack s, int pct) {
        ModConfig.memoryWarnPercent = pct;
        ModConfig.saveConfig();
        send(s, "[CreateTrain] 内存预警阈值=" + ModConfig.memoryWarnPercent + "%（堆占用超过后 HUD 红字提醒）");
        return 1;
    }

    private static int setShadowDist(CommandSourceStack s, int blocks) {
        ModConfig.shadowCullDistance = blocks;
        ModConfig.saveConfig();
        send(s, "[CreateTrain] 阴影剔除距离=" + blocks + " 格");
        return 1;
    }
}
