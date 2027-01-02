package com.createtrain.optimization.gui;

import com.createtrain.optimization.blockentity.BlockEntityThrottleHandler;
import com.createtrain.optimization.chunk.ChunkFreezeHandler;
import com.createtrain.optimization.config.ModConfig;
import com.createtrain.optimization.entity.EntityThrottleHandler;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.util.Locale;

public class PerformanceConfigScreen extends Screen {
    private static final float[] HUD_SCALES = {0.5f, 0.6f, 0.7f, 0.85f, 1.0f, 1.25f};
    private static final int[] BG_ALPHAS = {0, 60, 120, 160, 210, 255};
    private static final double[] SHADOW_DISTANCES = {16.0, 24.0, 32.0, 48.0, 64.0};
    private static final int[] PARTICLE_CAPS = {1500, 2500, 4000, 6000};

    private final Screen parent;

    public PerformanceConfigScreen(Screen parent) {
        super(Component.literal("Create Train 优化引擎 v2.5.0 设置"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        super.init();
        int cx = this.width / 2;
        boolean ultraCompact = this.height < 260;
        boolean compact = this.height < 310;
        int y = ultraCompact ? 24 : (compact ? 26 : 32);
        int bw = 175;
        int bh = ultraCompact ? 15 : (compact ? 17 : 20);
        int gap = ultraCompact ? 17 : (compact ? 19 : 22);
        int secGap = ultraCompact ? 2 : (compact ? 3 : 5);

        // Row 0: HUD Master + Position
        this.addRenderableWidget(Button.builder(
                Component.literal("HUD 监控: " + (ModConfig.enableHud ? "§a[开启]" : "§c[关闭]")),
                b -> {
                    ModConfig.enableHud = !ModConfig.enableHud;
                    ModConfig.saveConfig();
                    b.setMessage(Component.literal("HUD 监控: " + (ModConfig.enableHud ? "§a[开启]" : "§c[关闭]")));
                }).pos(cx - bw - 4, y).size(bw, bh).build());

        this.addRenderableWidget(Button.builder(
                Component.literal("HUD 位置: " + getPosName(ModConfig.hudPosition)),
                b -> {
                    ModConfig.hudPosition = nextPos(ModConfig.hudPosition);
                    ModConfig.saveConfig();
                    b.setMessage(Component.literal("HUD 位置: " + getPosName(ModConfig.hudPosition)));
                }).pos(cx + 4, y).size(bw, bh).build());

        // Row 1: FPS + CPU
        this.addRenderableWidget(Button.builder(
                Component.literal("帧率/MSPT: " + (ModConfig.showFps ? "§a✔" : "§c✘")),
                b -> {
                    ModConfig.showFps = !ModConfig.showFps;
                    ModConfig.saveConfig();
                    b.setMessage(Component.literal("帧率/MSPT: " + (ModConfig.showFps ? "§a✔" : "§c✘")));
                }).pos(cx - bw - 4, y + gap).size(bw, bh).build());

        this.addRenderableWidget(Button.builder(
                Component.literal("CPU 占用: " + (ModConfig.showCpu ? "§a✔" : "§c✘")),
                b -> {
                    ModConfig.showCpu = !ModConfig.showCpu;
                    ModConfig.saveConfig();
                    b.setMessage(Component.literal("CPU 占用: " + (ModConfig.showCpu ? "§a✔" : "§c✘")));
                }).pos(cx + 4, y + gap).size(bw, bh).build());

        // Row 2: RAM + GPU
        this.addRenderableWidget(Button.builder(
                Component.literal("堆与系统内存: " + (ModConfig.showRam ? "§a✔" : "§c✘")),
                b -> {
                    ModConfig.showRam = !ModConfig.showRam;
                    ModConfig.saveConfig();
                    b.setMessage(Component.literal("堆与系统内存: " + (ModConfig.showRam ? "§a✔" : "§c✘")));
                }).pos(cx - bw - 4, y + gap * 2).size(bw, bh).build());

        this.addRenderableWidget(Button.builder(
                Component.literal("显卡/显存(异步): " + (ModConfig.showGpu ? "§a✔" : "§c✘")),
                b -> {
                    ModConfig.showGpu = !ModConfig.showGpu;
                    ModConfig.saveConfig();
                    b.setMessage(Component.literal("显卡/显存(异步): " + (ModConfig.showGpu ? "§a✔" : "§c✘")));
                }).pos(cx + 4, y + gap * 2).size(bw, bh).build());

        // Row 3: Optimizations panel + Progress bars
        this.addRenderableWidget(Button.builder(
                Component.literal("优化项详情: " + (ModConfig.showOptimizations ? "§a✔" : "§c✘")),
                b -> {
                    ModConfig.showOptimizations = !ModConfig.showOptimizations;
                    ModConfig.saveConfig();
                    b.setMessage(Component.literal("优化项详情: " + (ModConfig.showOptimizations ? "§a✔" : "§c✘")));
                }).pos(cx - bw - 4, y + gap * 3).size(bw, bh).build());

        this.addRenderableWidget(Button.builder(
                Component.literal("HUD 进度条: " + (ModConfig.showBars ? "§a✔" : "§c✘")),
                b -> {
                    ModConfig.showBars = !ModConfig.showBars;
                    ModConfig.saveConfig();
                    b.setMessage(Component.literal("HUD 进度条: " + (ModConfig.showBars ? "§a✔" : "§c✘")));
                }).pos(cx + 4, y + gap * 3).size(bw, bh).build());

        // Row 4: HUD Scale + BG Alpha
        this.addRenderableWidget(Button.builder(
                Component.literal("HUD 缩放: §b[" + String.format(Locale.ROOT, "%.2fx", ModConfig.hudScale) + "]"),
                b -> {
                    float next = HUD_SCALES[0];
                    for (float s : HUD_SCALES) {
                        if (s > ModConfig.hudScale + 0.001f) { next = s; break; }
                    }
                    ModConfig.hudScale = next;
                    ModConfig.saveConfig();
                    b.setMessage(Component.literal("HUD 缩放: §b[" + String.format(Locale.ROOT, "%.2fx", ModConfig.hudScale) + "]"));
                }).pos(cx - bw - 4, y + gap * 4).size(bw, bh).build());

        this.addRenderableWidget(Button.builder(
                Component.literal("背景透明度: §b[" + ModConfig.hudBgAlpha + "]"),
                b -> {
                    int next = BG_ALPHAS[0];
                    for (int a : BG_ALPHAS) {
                        if (a > ModConfig.hudBgAlpha) { next = a; break; }
                    }
                    ModConfig.hudBgAlpha = next;
                    ModConfig.saveConfig();
                    b.setMessage(Component.literal("背景透明度: §b[" + ModConfig.hudBgAlpha + "]"));
                }).pos(cx + 4, y + gap * 4).size(bw, bh).build());

        // Row 5: Struts CME Fix + Particle Guard
        this.addRenderableWidget(Button.builder(
                Component.literal("Struts 崩溃修复: " + (ModConfig.enableStrutCmeFix ? "§a[开]" : "§c[关]")),
                b -> {
                    ModConfig.enableStrutCmeFix = !ModConfig.enableStrutCmeFix;
                    ModConfig.saveConfig();
                    b.setMessage(Component.literal("Struts 崩溃修复: " + (ModConfig.enableStrutCmeFix ? "§a[开]" : "§c[关]")));
                }).pos(cx - bw - 4, y + gap * 5 + secGap).size(bw, bh).build());

        this.addRenderableWidget(Button.builder(
                Component.literal("粒子突发限流: " + (ModConfig.enableParticleBurstGuard ? "§a[开]" : "§c[关]")),
                b -> {
                    ModConfig.enableParticleBurstGuard = !ModConfig.enableParticleBurstGuard;
                    ModConfig.saveConfig();
                    b.setMessage(Component.literal("粒子突发限流: " + (ModConfig.enableParticleBurstGuard ? "§a[开]" : "§c[关]")));
                }).pos(cx + 4, y + gap * 5 + secGap).size(bw, bh).build());

        // Row 6: Particle Soft Cap + Far Shadow Cull
        this.addRenderableWidget(Button.builder(
                Component.literal("粒子软上限: §e[" + ModConfig.particleSoftCap + "]"),
                b -> {
                    int next = PARTICLE_CAPS[0];
                    for (int c : PARTICLE_CAPS) {
                        if (c > ModConfig.particleSoftCap) { next = c; break; }
                    }
                    ModConfig.particleSoftCap = next;
                    ModConfig.particleHardCap = Math.max(next + 1500, 4500);
                    ModConfig.saveConfig();
                    b.setMessage(Component.literal("粒子软上限: §e[" + ModConfig.particleSoftCap + "]"));
                }).pos(cx - bw - 4, y + gap * 6 + secGap).size(bw, bh).build());

        this.addRenderableWidget(Button.builder(
                Component.literal("远距实体阴影剔除: " + (ModConfig.enableFarShadowCull ? "§a[开]" : "§c[关]")),
                b -> {
                    ModConfig.enableFarShadowCull = !ModConfig.enableFarShadowCull;
                    ModConfig.saveConfig();
                    b.setMessage(Component.literal("远距实体阴影剔除: " + (ModConfig.enableFarShadowCull ? "§a[开]" : "§c[关]")));
                }).pos(cx + 4, y + gap * 6 + secGap).size(bw, bh).build());

        // Row 7: Shadow Cull Distance + Opt-1 Entity Throttle
        this.addRenderableWidget(Button.builder(
                Component.literal("阴影剔除距离: §e[" + (int) ModConfig.shadowCullDistance + " 格]"),
                b -> {
                    double next = SHADOW_DISTANCES[0];
                    for (double d : SHADOW_DISTANCES) {
                        if (d > ModConfig.shadowCullDistance + 0.1) { next = d; break; }
                    }
                    ModConfig.shadowCullDistance = next;
                    ModConfig.saveConfig();
                    b.setMessage(Component.literal("阴影剔除距离: §e[" + (int) ModConfig.shadowCullDistance + " 格]"));
                }).pos(cx - bw - 4, y + gap * 7 + secGap).size(bw, bh).build());

        this.addRenderableWidget(Button.builder(
                Component.literal("远距实体节流: " + (ModConfig.entityThrottleEnabled ? "§a[开]" : "§c[关]")),
                b -> {
                    ModConfig.entityThrottleEnabled = !ModConfig.entityThrottleEnabled;
                    ModConfig.saveConfig();
                    EntityThrottleHandler.refreshFromConfig();
                    b.setMessage(Component.literal("远距实体节流: " + (ModConfig.entityThrottleEnabled ? "§a[开]" : "§c[关]")));
                }).pos(cx + 4, y + gap * 7 + secGap).size(bw, bh).build());

        // Row 8: Opt-2 Item Throttle + Fluid Throttle
        this.addRenderableWidget(Button.builder(
                Component.literal("远距物品节流: " + (ModConfig.throttleItemsEnabled ? "§a[开]" : "§c[关]")),
                b -> {
                    ModConfig.throttleItemsEnabled = !ModConfig.throttleItemsEnabled;
                    ModConfig.saveConfig();
                    EntityThrottleHandler.refreshFromConfig();
                    b.setMessage(Component.literal("远距物品节流: " + (ModConfig.throttleItemsEnabled ? "§a[开]" : "§c[关]")));
                }).pos(cx - bw - 4, y + gap * 8 + secGap).size(bw, bh).build());

        this.addRenderableWidget(Button.builder(
                Component.literal("远距流体降频: " + (ModConfig.fluidThrottleEnabled ? "§a[开]" : "§c[关]")),
                b -> {
                    ModConfig.fluidThrottleEnabled = !ModConfig.fluidThrottleEnabled;
                    ModConfig.saveConfig();
                    EntityThrottleHandler.refreshFromConfig();
                    b.setMessage(Component.literal("远距流体降频: " + (ModConfig.fluidThrottleEnabled ? "§a[开]" : "§c[关]")));
                }).pos(cx + 4, y + gap * 8 + secGap).size(bw, bh).build());

        // Row 9: Opt-2b Goal/Push AI Throttle + Opt-3 Create Visual BE Throttle
        this.addRenderableWidget(Button.builder(
                Component.literal("远距 AI/推挤降频: " + (ModConfig.goalThrottleEnabled ? "§a[开]" : "§c[关]")),
                b -> {
                    ModConfig.goalThrottleEnabled = !ModConfig.goalThrottleEnabled;
                    ModConfig.saveConfig();
                    EntityThrottleHandler.refreshFromConfig();
                    b.setMessage(Component.literal("远距 AI/推挤降频: " + (ModConfig.goalThrottleEnabled ? "§a[开]" : "§c[关]")));
                }).pos(cx - bw - 4, y + gap * 9 + secGap).size(bw, bh).build());

        this.addRenderableWidget(Button.builder(
                Component.literal("视觉 BE 节流(实验): " + (ModConfig.beThrottleEnabled ? "§a[开]" : "§c[关]")),
                b -> {
                    ModConfig.beThrottleEnabled = !ModConfig.beThrottleEnabled;
                    ModConfig.saveConfig();
                    BlockEntityThrottleHandler.refreshFromConfig();
                    b.setMessage(Component.literal("视觉 BE 节流(实验): " + (ModConfig.beThrottleEnabled ? "§a[开]" : "§c[关]")));
                }).pos(cx + 4, y + gap * 9 + secGap).size(bw, bh).build());

        // Row 10: Opt-4 Chunk Freeze Toggle + Memory Pressure Warning
        this.addRenderableWidget(Button.builder(
                Component.literal("区域冻结总开关: " + (ModConfig.freezeEnabled ? "§a[开]" : "§c[关]")),
                b -> {
                    ModConfig.freezeEnabled = !ModConfig.freezeEnabled;
                    ModConfig.saveConfig();
                    ChunkFreezeHandler.refreshFromConfig();
                    b.setMessage(Component.literal("区域冻结总开关: " + (ModConfig.freezeEnabled ? "§a[开]" : "§c[关]")));
                }).pos(cx - bw - 4, y + gap * 10 + secGap).size(bw, bh).build());

        this.addRenderableWidget(Button.builder(
                Component.literal("内存压力预警: " + (ModConfig.showMemoryWarning ? "§a[开]" : "§c[关]")),
                b -> {
                    ModConfig.showMemoryWarning = !ModConfig.showMemoryWarning;
                    ModConfig.saveConfig();
                    b.setMessage(Component.literal("内存压力预警: " + (ModConfig.showMemoryWarning ? "§a[开]" : "§c[关]")));
                }).pos(cx + 4, y + gap * 10 + secGap).size(bw, bh).build());

        this.addRenderableWidget(Button.builder(
                Component.literal("保存并返回"),
                b -> {
                    ModConfig.saveConfig();
                    if (this.minecraft != null) this.minecraft.setScreen(this.parent);
                }).pos(cx - 90, this.height - (ultraCompact ? 18 : (compact ? 21 : 25))).size(180, bh).build());
    }

    private static String getPosName(String p) {
        if ("top_right".equalsIgnoreCase(p)) return "§b右上角";
        if ("bottom_left".equalsIgnoreCase(p)) return "§b左下角";
        if ("bottom_right".equalsIgnoreCase(p)) return "§b右下角";
        return "§b左上角";
    }

    private static String nextPos(String p) {
        if ("top_left".equalsIgnoreCase(p)) return "top_right";
        if ("top_right".equalsIgnoreCase(p)) return "bottom_right";
        if ("bottom_right".equalsIgnoreCase(p)) return "bottom_left";
        return "top_left";
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float pt) {
        super.render(g, mx, my, pt);
        g.drawCenteredString(this.font, this.title, this.width / 2, 7, 0xFFFFAA00);
        g.drawCenteredString(this.font, "§7零渲染线程阻塞异步监控 + 真实防崩溃/帧时间保护项", this.width / 2, 16, 0xAAAAAA);
    }

    @Override
    public void onClose() {
        ModConfig.saveConfig();
        if (this.minecraft != null) this.minecraft.setScreen(this.parent);
    }
}
