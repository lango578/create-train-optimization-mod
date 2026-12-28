package com.createtrain.optimization.entity;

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
 * Opt-1: 远距被动实体 AI 节流（纯事件，零 mixin）+ Opt-2 物品实体扩展与流体降频门卫。
 *
 * 依据: docs/PERF_FINDINGS.md —— Server thread 最大热区是实体 tick 链，
 * 且该链上已叠加 Sable/Lithium/C2ME 等 mixin。本类不重写任何方法语义，
 * 只在 NeoForge 公开的可取消事件 EntityTickEvent.Pre 上按固定相位跳过 tick，
 * 即"减少调用次数"，与上述 mod 正交。流体降频的门卫逻辑集中在此，
 * 供 EntityFluidThrottleMixin（唯一触碰 vanilla 的注入点）调用。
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

    private static void onEntityTickPre(EntityTickEvent.Pre event) {
        if (!enabled) return;
        Entity e = event.getEntity();
        if (e.level().isClientSide) return;

        boolean isItem = e instanceof ItemEntity;
        // Create 载具是 AbstractContraptionEntity，既非 Mob 也非 ItemEntity，天然豁免
        if (!(e instanceof Mob) && !isItem) return;
        if (isItem && !itemsEnabled) return;

        // 相位语义（v2.1.1 实测定版）：每 skipFactor 刻只放行 1 刻，其余进入取消判定。
        long gt = e.level().getGameTime();
        if (((gt + e.getId()) % skipFactor) == 0) return;

        if (e.isPassenger() || e.getVehicle() != null) return;
        if (e.hasCustomName() || e.isCurrentlyGlowing()) return;
        if (!isItem && (e.getType().is(Tags.EntityTypes.BOSSES) || e instanceof Warden)) return;

        ResourceLocation key = BuiltInRegistries.ENTITY_TYPE.getKey(e.getType());
        if (key != null && blacklist.contains(key.getNamespace())) return;

        if (!(e.level() instanceof ServerLevel level)) return;
        long distSq = distanceSq;
        if (distSq >= 0L) {
            List<ServerPlayer> players = level.players();
            double x = e.getX(), y = e.getY(), z = e.getZ();
            for (int i = 0, n = players.size(); i < n; i++) {
                ServerPlayer p = players.get(i);
                if (p.level() != level) continue;
                double dx = p.getX() - x, dy = p.getY() - y, dz = p.getZ() - z;
                if (dx * dx + dy * dy + dz * dz <= distSq) return;
            }
        }
        OptimizationStats.recordThrottledTick();
        event.setCanceled(true);
    }

    /**
     * Opt-2b：MobGoalThrottleMixin / LivingEntityPushThrottleMixin 的共享门卫。
     * 返回 true 表示本刻跳过 serverAiStep / pushEntities。相位用 goalSkip（默认 3，
     * 与 Opt-1 的 skipFactor=4 互素，保证放行刻里也有刻做决策）；豁免面与 Opt-1 相同：
     * Boss/Warden/骑乘/被骑乘/命名/发光/客户端侧/黑名单命名空间/近场（48 格内）。
     */
    public static boolean shouldSkipGoalAI(Mob e) {
        if (!goalEnabled) return false;
        if (e.level().isClientSide) return false;
        if (((e.level().getGameTime() + e.getId()) % goalSkip) == 0) return false;
        if (e.isPassenger() || e.getVehicle() != null) return false;
        if (e.hasCustomName() || e.isCurrentlyGlowing()) return false;
        if (e.getType().is(Tags.EntityTypes.BOSSES) || e instanceof Warden) return false;
        ResourceLocation key = BuiltInRegistries.ENTITY_TYPE.getKey(e.getType());
        if (key != null && blacklist.contains(key.getNamespace())) return false;
        if (!(e.level() instanceof ServerLevel level)) return false;
        long dsq = distanceSq;
        if (dsq < 0L) return true; // 不限距离（最激进）
        List<ServerPlayer> players = level.players();
        double x = e.getX(), y = e.getY(), z = e.getZ();
        for (int i = 0, n = players.size(); i < n; i++) {
            ServerPlayer p = players.get(i);
            if (p.level() != level) continue;
            double dx = p.getX() - x, dy = p.getY() - y, dz = p.getZ() - z;
            if (dx * dx + dy * dy + dz * dz <= dsq) return false;
        }
        return true;
    }

    /**
     * Opt-2：EntityFluidThrottleMixin 的门卫。返回 true 表示本刻跳过流体状态检查。
     * 只做"降频"，不改方法内部语义；玩家/投射物/Boss/船/矿车/骑乘/命名/发光/黑名单命名空间实体一律不生效。
     */
    public static boolean shouldSkipFluidUpdate(Entity e) {
        if (!fluidEnabled) return false;
        if (e.level().isClientSide) return false;
        if (e instanceof Player || e instanceof Projectile) return false;
        if (((e.level().getGameTime() + e.getId()) % fluidInterval) == 0) return false;
        if (e.isPassenger() || e.getVehicle() != null) return false;
        if (e.hasCustomName() || e.isCurrentlyGlowing()) return false;
        if (e.getType().is(Tags.EntityTypes.BOSSES)
                || e.getType().is(Tags.EntityTypes.BOATS)
                || e.getType().is(Tags.EntityTypes.MINECARTS)
                || e instanceof Warden) {
            return false;
        }
        ResourceLocation key = BuiltInRegistries.ENTITY_TYPE.getKey(e.getType());
        if (key != null && blacklist.contains(key.getNamespace())) return false;
        if (!(e.level() instanceof ServerLevel level)) return false;
        long distSq = fluidDistanceSq;
        if (distSq >= 0L) {
            List<ServerPlayer> players = level.players();
            double x = e.getX(), y = e.getY(), z = e.getZ();
            for (int i = 0, n = players.size(); i < n; i++) {
                ServerPlayer p = players.get(i);
                if (p.level() != level) continue;
                double dx = p.getX() - x, dy = p.getY() - y, dz = p.getZ() - z;
                if (dx * dx + dy * dy + dz * dz <= distSq) return false;
            }
        }
        return true;
    }
}
