package com.createtrain.optimization.entity;

import com.createtrain.optimization.chunk.ChunkFreezeHandler;
import com.createtrain.optimization.config.ModConfig;
import com.createtrain.optimization.runtime.OptimizationStats;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.warden.Warden;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.Tags;
import net.neoforged.neoforge.event.tick.EntityTickEvent;

import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Opt-1: 远距被动实体 AI 节流（纯事件，零 mixin）+ Opt-2 物品实体扩展与流体降频门卫
 * + Opt-2b 远距 Mob AI 决策与推挤降频门卫 + Opt-4 冻结区实体整刻卸载。
 */
public final class EntityThrottleHandler {

    private static volatile Set<String> blacklist = defaultBlacklist();
    private static volatile int skipFactor = 4;
    private static volatile long distanceSq = 48L * 48L;
    private static volatile boolean enabled = true;
    private static volatile boolean itemsEnabled = true;
    private static volatile boolean fluidEnabled = true;
    // 默认 3（与 skipFactor=4 互素），避免与 Opt-1 相位同余导致流体降频空转
    private static volatile int fluidInterval = 3;
    private static volatile long fluidDistanceSq = 32L * 32L;
    // Opt-2b：放行刻内 goal/push 二级降频（默认 3，与 skipFactor=4 互素防同余空转）
    private static volatile boolean goalEnabled = true;
    private static volatile int goalSkip = 3;

    private EntityThrottleHandler() {
    }

    private static Set<String> defaultBlacklist() {
        return new HashSet<>(Arrays.asList(
                "create", "railways", "sable", "aeronautics",
                "tacz", "touhou_little_maid", "ars_nouveau",
                "alexscaves", "alexsmobs", "cataclysm", "dmr",
                "supplementaries", "waystones", "computercraft",
                "superbwarfare", "immersive_aircraft", "swem"));
    }

    /** 由主类与命令侧统一调用，配置变更即时生效（volatile 写）。 */
    public static void refreshFromConfig() {
        enabled = ModConfig.entityThrottleEnabled;
        int f = ModConfig.entityThrottleSkipFactor;
        skipFactor = f < 2 ? 2 : Math.min(f, 20);
        int d = ModConfig.entityThrottleDistance;
        // 0 = 不限距离（最激进，跳过玩家距离豁免）
        distanceSq = d <= 0 ? -1L : (long) d * d;
        itemsEnabled = ModConfig.throttleItemsEnabled;
        fluidEnabled = ModConfig.fluidThrottleEnabled;
        int fi = ModConfig.fluidThrottleInterval;
        fluidInterval = fi < 2 ? 2 : Math.min(fi, 8);
        int fd = ModConfig.fluidThrottleDistance;
        fluidDistanceSq = fd <= 0 ? -1L : (long) fd * fd;
        goalEnabled = ModConfig.goalThrottleEnabled;
        int gs = ModConfig.goalThrottleSkip;
        goalSkip = gs < 2 ? 2 : Math.min(gs, 8);
        String csv = ModConfig.entityThrottleBlacklist;
        Set<String> next = new HashSet<>();
        if (csv != null) {
            for (String s : csv.split(",")) {
                String t = s.trim().toLowerCase(Locale.ROOT);
                if (!t.isEmpty()) next.add(t);
            }
        }
        blacklist = next;
    }

    public static void register() {
        NeoForge.EVENT_BUS.addListener(EntityThrottleHandler::onEntityTickPre);
        registered = true;
    }

    private static volatile boolean registered = false;

    /** /ctopt status 用：监听器确已挂上事件总线。 */
    public static boolean isFullyActive() {
        return registered;
    }

    private static boolean hasNearbyNonSpectatorPlayer(ServerLevel level, double x, double y, double z, long distSq) {
        List<ServerPlayer> players = level.players();
        for (int i = 0, n = players.size(); i < n; i++) {
            ServerPlayer p = players.get(i);
            if (p.level() != level || p.isSpectator()) continue;
            double dx = p.getX() - x, dy = p.getY() - y, dz = p.getZ() - z;
            if (dx * dx + dy * dy + dz * dz <= distSq) return true;
        }
        return false;
    }

    private static void onEntityTickPre(EntityTickEvent.Pre event) {
        Entity e = event.getEntity();
        if (e.level().isClientSide) return;

        // Opt-4：冻结区优先于 Opt-1 —— 区内 Mob 与掉落物每刻 0 tick（不受 throttle_items 开关牵连；保护名单永不冻）
        if (ChunkFreezeHandler.isFrozenEntity(e)) {
            if ((e instanceof Mob || e instanceof ItemEntity) && !isProtected(e)) {
                OptimizationStats.recordFrozenEntity();
                event.setCanceled(true);
            }
            return;
        }
        if (!enabled) return;

        boolean isItem = e instanceof ItemEntity;
        // Create 载具是 AbstractContraptionEntity，既非 Mob 也非 ItemEntity，天然豁免
        if (!(e instanceof Mob) && !isItem) return;
        if (isItem && !itemsEnabled) return;

        // 相位语义（v2.1.1 实测定版）：每 skipFactor 刻只放行 1 刻，其余进入取消判定。
        long gt = e.level().getGameTime();
        if (((gt + e.getId()) % skipFactor) == 0) return;

        if (isProtected(e)) return;

        if (!(e.level() instanceof ServerLevel level)) return;
        long distSq = distanceSq;
        if (distSq >= 0L && hasNearbyNonSpectatorPlayer(level, e.getX(), e.getY(), e.getZ(), distSq)) {
            return;
        }
        OptimizationStats.recordThrottledTick();
        event.setCanceled(true);
    }

    /** Opt-1/Opt-2b/Opt-4 共享保护名单：乘客/正被骑乘的坐骑/命名/发光/Boss/Warden/黑名单命名空间。 */
    private static boolean isProtected(Entity e) {
        if (e.isPassenger() || e.isVehicle()) return true;
        if (e.hasCustomName() || e.isCurrentlyGlowing()) return true;
        if (e.getType().is(Tags.EntityTypes.BOSSES) || e instanceof Warden) return true;
        ResourceLocation key = BuiltInRegistries.ENTITY_TYPE.getKey(e.getType());
        return key != null && blacklist.contains(key.getNamespace());
    }

    /**
     * Opt-2b：MobGoalThrottleMixin / LivingEntityPushThrottleMixin 的共享门卫。
     * 返回 true 表示本刻跳过 serverAiStep / pushEntities。
     */
    public static boolean shouldSkipGoalAI(Mob e) {
        if (!goalEnabled) return false;
        if (e.level().isClientSide) return false;
        if (((e.level().getGameTime() + e.getId()) % goalSkip) == 0) return false;
        if (isProtected(e)) return false;
        if (!(e.level() instanceof ServerLevel level)) return false;
        long dsq = distanceSq;
        if (dsq < 0L) return true;
        return !hasNearbyNonSpectatorPlayer(level, e.getX(), e.getY(), e.getZ(), dsq);
    }

    /**
     * Opt-2：EntityFluidThrottleMixin 的门卫。返回 true 表示本刻跳过流体状态检查。
     * 玩家/投射物/Boss/船/矿车/乘客/坐骑/命名/发光/黑名单命名空间实体一律不生效。
     */
    public static boolean shouldSkipFluidUpdate(Entity e) {
        if (!fluidEnabled) return false;
        if (e.level().isClientSide) return false;
        if (e instanceof Player || e instanceof Projectile) return false;
        if (((e.level().getGameTime() + e.getId()) % fluidInterval) == 0) return false;
        if (isProtected(e)) return false;
        if (e.getType().is(Tags.EntityTypes.BOATS) || e.getType().is(Tags.EntityTypes.MINECARTS)) {
            return false;
        }
        if (!(e.level() instanceof ServerLevel level)) return false;
        long distSq = fluidDistanceSq;
        if (distSq >= 0L && hasNearbyNonSpectatorPlayer(level, e.getX(), e.getY(), e.getZ(), distSq)) {
            return false;
        }
        return true;
    }
}
