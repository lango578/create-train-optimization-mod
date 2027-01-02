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
 * Opt-2b 附带：远距 Mob 的 pushEntities（实体间推挤扫描）同相位降频。
 * 独立记入 pushStepsSkipped 计数，避免与 serverAiStep 混记翻倍。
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
