package com.createtrain.optimization.mixin;

import com.createtrain.optimization.config.ModConfig;
import com.createtrain.optimization.runtime.OptimizationStats;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Skips vanilla flat entity blob-shadows beyond {@code shadowCullDistance} blocks.
 * Never culls player shadows; eliminates sub-pixel blob-shadow geometry cost in
 * entity-dense farms, stations, and towns when vanilla shadows are active.
 */
@Mixin(EntityRenderDispatcher.class)
public abstract class FarEntityShadowCullMixin {

    @Inject(method = "renderShadow", at = @At("HEAD"), cancellable = true)
    private static void createtrain$cullFarEntityShadow(
            PoseStack poseStack,
            MultiBufferSource buffer,
            Entity entity,
            float weight,
            float partialTicks,
            LevelReader level,
            float size,
            CallbackInfo ci
    ) {
        OptimizationStats.markShadowMixinLoaded();
        if (!ModConfig.enableFarShadowCull || entity == null || entity instanceof Player) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        Camera camera = mc.gameRenderer != null ? mc.gameRenderer.getMainCamera() : null;
        if (camera == null) {
            return;
        }
        Vec3 camPos = camera.getPosition();
        double dx = entity.getX() - camPos.x;
        double dy = entity.getY() - camPos.y;
        double dz = entity.getZ() - camPos.z;
        double maxDist = ModConfig.shadowCullDistance;
        if (dx * dx + dy * dy + dz * dz > maxDist * maxDist) {
            OptimizationStats.recordShadowCulled();
            ci.cancel();
        }
    }
}
