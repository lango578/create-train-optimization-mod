package com.createtrain.optimization.mixin;

import com.createtrain.optimization.entity.EntityThrottleHandler;
import com.createtrain.optimization.runtime.OptimizationStats;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Opt-2b 附带：远距 Mob 的 pushEntities（实体间推挤扫描，内部走
 * Level.getEntities→EntitySectionStorage 全列扫描）同相位降频。
 * j220 实测 pushEntities 1,460ms/240s（其中 getEntities 1,396ms）。
 * 只对 Mob 生效（物品/经验球不命中此门卫）；豁免面与 serverAiStep 门卫一致。
 */
@Mixin(LivingEntity.class)
public abstract class LivingEntityPushThrottleMixin {

    @Inject(method = "pushEntities()V", at = @At("HEAD"), cancellable = true)
    private void createtrain$throttlePush(CallbackInfo ci) {
        if (!OptimizationStats.isPushMixinLoaded()) {
            OptimizationStats.markPushMixinLoaded();
        }
        LivingEntity self = (LivingEntity) (Object) this;
        if (!(self instanceof Mob mob)) return;
        if (EntityThrottleHandler.shouldSkipGoalAI(mob)) {
            OptimizationStats.recordPushStepSkipped();
            ci.cancel();
        }
    }
}
