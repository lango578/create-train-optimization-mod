package com.createtrain.optimization.blockentity;

import com.createtrain.optimization.config.ModConfig;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Opt-3：远距"纯视觉"方块实体 tick 降频（SmartBlockEntityTicker 门卫）。
 *
 * 依据：T3/T4（伙伴）与 T1/T2（用户本机）双份实机毫秒证据——Create 动力网的稳态开销
 * 在 SmartBlockEntity.forEachBehaviour 每刻遍历（约 1.0-1.9% 墙钟）。本类与 Opt-1/2 同一
 * 哲学：只减少调用，不重写任何 mod 语义；白名单按**精确类名**匹配（KineticBlockEntity 的
 * 直接子类里磨粉机/风机/压机/破碎轮全是加工件，类继承无法区分，必须精确匹配）。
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
        for (String s : csv.split(",")) {
            String t = s.trim();
            if (!t.isEmpty()) next.add(t);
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
        // 与伙伴 v2.2.0 审计修正同语义：0/负数 = 不限距离（最激进，全部降频）
        distanceSq = d <= 0 ? -1L : (long) d * d;
        String csv = ModConfig.beThrottleWhitelist;
        whitelist = parse(csv == null || csv.isBlank() ? DEFAULT_WHITELIST : csv);
    }

    /** mixin 注入成功标记（/ctopt be status 实证用）。 */
    public static void markMixinLoaded() {
        registered = true;
    }

    public static boolean isFullyActive() {
        return registered;
    }

    public static boolean shouldSkip(Level level, BlockPos pos, BlockEntity be) {
        if (!enabled) return false;
        if (level == null || pos == null || be == null) return false;
        if (level.isClientSide) return false;
        if (!whitelist.contains(be.getClass().getName())) return false;
        if (Math.floorMod(level.getGameTime() + pos.asLong(), skip) == 0) return false;
        if (distanceSq < 0L) return true; // 不限距离：直接降频
        if (!(level instanceof ServerLevel serverLevel)) return false;
        List<ServerPlayer> players = serverLevel.players();
        double x = pos.getX() + 0.5, y = pos.getY() + 0.5, z = pos.getZ() + 0.5;
        for (int i = 0; i < players.size(); i++) {
            ServerPlayer p = players.get(i);
            if (p.level() != level) continue;
            double dx = p.getX() - x, dy = p.getY() - y, dz = p.getZ() - z;
            if (dx * dx + dy * dy + dz * dz <= distanceSq) return false;
        }
        return true;
    }
}
