package com.createtrain.optimization.chunk;

import com.createtrain.optimization.config.ModConfig;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Opt-4：手动区域冻结（纯自研实现，零新增 mixin）。
 *
 * 与 Opt-1 的区别：Opt-1 按"离最近玩家距离"自动降频（远场仍跑 1/skipFactor），
 * 冻结则是玩家显式圈定的矩形区块——区内实体/Create 系 BE 每刻 0 tick，属
 * "行为卸载"而非无损加速，只应圈选闲置区域。保护区（永久不冻）：
 * 载具/坐骑/命名/发光/Boss/Warden/黑名单命名空间的实体，以及
 * com.simibubi.create.content.trains.* 的车站与轨道 BE（火车运转链）。
 *
 * 热路径直接按 {@link ResourceLocation} 比较维度，避免每刻分配字符串；
 * 增删改与配置回读均加锁并强制执行世界边界（±30,000,000）、单区最大 128 区块边长、
 * 最多 16 个区域与去重校验，彻底杜绝左移溢出与越界误冻全图。
 */
public final class ChunkFreezeHandler {

    public static final int MAX_AREAS = 16;
    public static final int MAX_SIDE_CHUNKS = 128;
    public static final int MAX_BLOCK_COORD = 30_000_000;

    public record Area(ResourceLocation dimId, int minCX, int minCZ, int maxCX, int maxCZ) {
        boolean contains(ResourceLocation d, int cx, int cz) {
            return dimId.equals(d) && cx >= minCX && cx <= maxCX && cz >= minCZ && cz <= maxCZ;
        }

        long chunkCount() {
            return (long) (maxCX - minCX + 1) * (maxCZ - minCZ + 1);
        }

        boolean sameBounds(Area other) {
            return dimId.equals(other.dimId)
                    && minCX == other.minCX && minCZ == other.minCZ
                    && maxCX == other.maxCX && maxCZ == other.maxCZ;
        }
    }

    /** 冻结时永不触碰的 Create BE 类前缀：车站/轨道/列车装配等火车运转链。 */
    private static final String FROZEN_BE_GUARD_PREFIX = "com.simibubi.create.content.trains.";
    private static final Object LOCK = new Object();

    private static volatile Area[] areas = new Area[0];
    private static volatile boolean enabled = true;

    private ChunkFreezeHandler() {
    }

    private static boolean isWithinWorldBounds(int coord) {
        return coord >= -MAX_BLOCK_COORD && coord <= MAX_BLOCK_COORD;
    }

    private static boolean isValidSideSpan(int minC, int maxC) {
        long span = (long) maxC - (long) minC + 1L;
        return span >= 1L && span <= MAX_SIDE_CHUNKS;
    }

    public static void refreshFromConfig() {
        synchronized (LOCK) {
            enabled = ModConfig.freezeEnabled;
            String csv = ModConfig.freezeAreas;
            List<Area> next = new ArrayList<>();
            if (csv != null && !csv.isBlank()) {
                for (String entry : csv.split(",")) {
                    if (next.size() >= MAX_AREAS) break;
                    String e = entry.trim();
                    if (e.isEmpty()) continue;
                    String[] f = e.split(";");
                    if (f.length != 5) continue;
                    ResourceLocation dimId = ResourceLocation.tryParse(f[0].trim());
                    if (dimId == null) continue;
                    try {
                        int x1 = Integer.parseInt(f[1].trim()), z1 = Integer.parseInt(f[2].trim());
                        int x2 = Integer.parseInt(f[3].trim()), z2 = Integer.parseInt(f[4].trim());
                        if (!isWithinWorldBounds(x1) || !isWithinWorldBounds(z1)
                                || !isWithinWorldBounds(x2) || !isWithinWorldBounds(z2)) {
                            continue;
                        }
                        int minCX = Math.min(x1, x2) >> 4, maxCX = Math.max(x1, x2) >> 4;
                        int minCZ = Math.min(z1, z2) >> 4, maxCZ = Math.max(z1, z2) >> 4;
                        if (!isValidSideSpan(minCX, maxCX) || !isValidSideSpan(minCZ, maxCZ)) {
                            continue;
                        }
                        Area candidate = new Area(dimId, minCX, minCZ, maxCX, maxCZ);
                        boolean dup = false;
                        for (Area existing : next) {
                            if (existing.sameBounds(candidate)) {
                                dup = true;
                                break;
                            }
                        }
                        if (!dup) {
                            next.add(candidate);
                        }
                    } catch (NumberFormatException ignored) {
                    }
                }
            }
            areas = next.toArray(new Area[0]);
        }
    }

    public static boolean isActive() {
        return enabled && areas.length > 0;
    }

    public static int areaCount() {
        return areas.length;
    }

    public static boolean isFrozen(Level level, int blockX, int blockZ) {
        Area[] a = areas;
        if (!enabled || a.length == 0) return false;
        if (!(level instanceof ServerLevel sl)) return false;
        ResourceLocation dim = sl.dimension().location();
        int cx = blockX >> 4, cz = blockZ >> 4;
        for (int i = 0; i < a.length; i++) {
            if (a[i].contains(dim, cx, cz)) return true;
        }
        return false;
    }

    public static boolean isFrozenEntity(Entity e) {
        return isFrozen(e.level(), e.getBlockX(), e.getBlockZ());
    }

    public static boolean isFrozenPos(Level level, BlockPos pos) {
        return isFrozen(level, pos.getX(), pos.getZ());
    }

    /** 冻结矩形内是否允许动这个 BE（trains 系永久豁免）。 */
    public static boolean isFrozenBeAllowed(Object be) {
        return be != null && !be.getClass().getName().startsWith(FROZEN_BE_GUARD_PREFIX);
    }

    /** @return 人类可读的新增结果描述；失败原因以 ! 开头。 */
    public static String addArea(String dim, int x1, int z1, int x2, int z2) {
        ResourceLocation dimId = dim != null ? ResourceLocation.tryParse(dim.trim()) : null;
        if (dimId == null) {
            return "!无效维度 ID: " + dim;
        }
        if (!isWithinWorldBounds(x1) || !isWithinWorldBounds(z1)
                || !isWithinWorldBounds(x2) || !isWithinWorldBounds(z2)) {
            return "!坐标超出世界边界（±" + MAX_BLOCK_COORD + "）";
        }
        int minCX = Math.min(x1, x2) >> 4, maxCX = Math.max(x1, x2) >> 4;
        int minCZ = Math.min(z1, z2) >> 4, maxCZ = Math.max(z1, z2) >> 4;
        if (!isValidSideSpan(minCX, maxCX) || !isValidSideSpan(minCZ, maxCZ)) {
            long spanX = (long) maxCX - (long) minCX + 1L;
            long spanZ = (long) maxCZ - (long) minCZ + 1L;
            return "!单区边长超出上限 " + MAX_SIDE_CHUNKS + " 区块（当前 " + spanX + "x" + spanZ + " 区块）";
        }
        synchronized (LOCK) {
            List<Area> next = new ArrayList<>(Arrays.asList(areas));
            if (next.size() >= MAX_AREAS) return "!区域数已达上限 " + MAX_AREAS + "，先 remove/clear";
            Area a = new Area(dimId, minCX, minCZ, maxCX, maxCZ);
            for (Area old : next) {
                if (old.sameBounds(a)) {
                    return "!该区域已存在";
                }
            }
            next.add(a);
            persistLocked(next);
            return "区块 " + a.minCX() + "," + a.minCZ() + " → " + a.maxCX() + "," + a.maxCZ()
                    + "（" + a.chunkCount() + " 区块，" + a.dimId() + "）";
        }
    }

    public static boolean removeArea(int index1) {
        synchronized (LOCK) {
            List<Area> next = new ArrayList<>(Arrays.asList(areas));
            if (index1 < 1 || index1 > next.size()) return false;
            next.remove(index1 - 1);
            persistLocked(next);
            return true;
        }
    }

    public static void clear() {
        synchronized (LOCK) {
            persistLocked(new ArrayList<>());
        }
    }

    public static List<String> describe() {
        List<String> out = new ArrayList<>();
        Area[] a = areas;
        for (int i = 0; i < a.length; i++) {
            out.add("[" + (i + 1) + "] " + a[i].dimId() + " 区块(" + a[i].minCX() + "," + a[i].minCZ()
                    + ")→(" + a[i].maxCX() + "," + a[i].maxCZ() + ") " + a[i].chunkCount() + "块");
        }
        return out;
    }

    private static void persistLocked(List<Area> list) {
        StringBuilder sb = new StringBuilder();
        for (Area a : list) {
            if (sb.length() > 0) sb.append(',');
            long minX = Math.max(-MAX_BLOCK_COORD, ((long) a.minCX()) << 4);
            long minZ = Math.max(-MAX_BLOCK_COORD, ((long) a.minCZ()) << 4);
            long maxX = Math.min(MAX_BLOCK_COORD, (((long) a.maxCX()) << 4) + 15L);
            long maxZ = Math.min(MAX_BLOCK_COORD, (((long) a.maxCZ()) << 4) + 15L);
            sb.append(a.dimId()).append(';')
                    .append(minX).append(';')
                    .append(minZ).append(';')
                    .append(maxX).append(';')
                    .append(maxZ);
        }
        ModConfig.freezeAreas = sb.toString();
        ModConfig.saveConfig();
        areas = list.toArray(new Area[0]);
    }
}
