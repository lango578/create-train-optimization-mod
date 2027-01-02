package com.createtrain.optimization.blockentity;

import com.createtrain.optimization.chunk.ChunkFreezeHandler;
import com.createtrain.optimization.config.ModConfig;
import com.createtrain.optimization.runtime.OptimizationStats;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Opt-3：远距"纯视觉"方块实体 tick 降频（SmartBlockEntityTicker 门卫）
 * + Opt-4：冻结区内 Create Smart BE 整刻跳过（trains.* 永久豁免）。
 */
public final class BlockEntityThrottleHandler {

    private static final String DEFAULT_WHITELIST =
            "com.simibubi.create.content.kinetics.simpleRelays.SimpleKineticBlockEntity,"
            + "com.simibubi.create.content.kinetics.simpleRelays.BracketedKineticBlockEntity,"
            + "com.simibubi.create.content.kinetics.base.DirectionalShaftHalvesBlockEntity,"
            + "com.simibubi.create.content.kinetics.gauge.SpeedGaugeBlockEntity,"
            + "com.simibubi.create.content.kinetics.gauge.StressGaugeBlockEntity";

    private static volatile boolean enabled = false;
    private static volatile int skip = 2;
    private static volatile long distanceSq = 48L * 48L;
    private static volatile Set<String> whitelist = parse(DEFAULT_WHITELIST);
    private static volatile boolean registered = false;

    private BlockEntityThrottleHandler() {
    }

    private static Set<String> parse(String csv) {
        Set<String> next = new HashSet<>();
        if (csv != null) {
            for (String s : csv.split(",")) {
                String t = s.trim();
                if (!t.isEmpty()) next.add(t);
            }
        }
        return next;
    }

    public static String defaultWhitelist() {
        return DEFAULT_WHITELIST;
    }

    public static void refreshFromConfig() {
        enabled = ModConfig.beThrottleEnabled;
        int s = ModConfig.beThrottleSkip;
        skip = s < 2 ? 2 : Math.min(s, 10);
        int d = ModConfig.beThrottleDistance;
        // 0/负数 = 不限距离（最激进，全部降频）
        distanceSq = d <= 0 ? -1L : (long) d * d;
        String csv = ModConfig.beThrottleWhitelist;
        whitelist = (csv == null) ? parse(DEFAULT_WHITELIST) : parse(csv);
    }

    /** mixin 注入成功标记（/ctopt be status 实证用）。 */
    public static void markMixinLoaded() {
        registered = true;
    }

    public static boolean isFullyActive() {
        return registered;
    }

    public static boolean shouldSkip(Level level, BlockPos pos, BlockEntity be) {
        if (level == null || pos == null || be == null) return false;
        if (level.isClientSide) return false;
        // Opt-4：冻结区整刻停摆——区内 Create 系 Smart BE 一律跳过（不受 be 开关与
        // 白名单限制），但 com.simibubi.create.content.trains.* 火车运转链永久豁免。
        if (ChunkFreezeHandler.isFrozenPos(level, pos)) {
            if (!ChunkFreezeHandler.isFrozenBeAllowed(be)) return false;
            OptimizationStats.recordFrozenBeSkipped();
            return true;
        }
        if (!enabled) return false;
        if (!whitelist.contains(be.getClass().getName())) return false;
        if (Math.floorMod(level.getGameTime() + pos.asLong(), skip) == 0) return false;
        if (distanceSq < 0L) {
            OptimizationStats.recordBlockEntityTickSkipped();
            return true;
        }
        if (!(level instanceof ServerLevel serverLevel)) return false;
        List<ServerPlayer> players = serverLevel.players();
        double x = pos.getX() + 0.5, y = pos.getY() + 0.5, z = pos.getZ() + 0.5;
        for (int i = 0; i < players.size(); i++) {
            ServerPlayer p = players.get(i);
            if (p.level() != level || p.isSpectator()) continue;
            double dx = p.getX() - x, dy = p.getY() - y, dz = p.getZ() - z;
            if (dx * dx + dy * dy + dz * dz <= distanceSq) return false;
        }
        OptimizationStats.recordBlockEntityTickSkipped();
        return true;
    }
}
