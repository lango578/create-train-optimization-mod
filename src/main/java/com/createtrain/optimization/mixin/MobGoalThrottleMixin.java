package com.createtrain.optimization.mixin;

import com.createtrain.optimization.entity.EntityThrottleHandler;
import com.createtrain.optimization.runtime.OptimizationStats;
import net.minecraft.world.entity.Mob;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Opt-2b：远距 Mob 目标选择器（AI 决策）二级降频。
 */
@Mixin(Mob.class)
public abstract class MobGoalThrottleMixin {

    @Inject(method = "serverAiStep()V", at = @At("HEAD"), cancellable = true)
    private void createtrain$throttleGoalStep(CallbackInfo ci) {
        if (!OptimizationStats.isGoalMixinLoaded()) {
            OptimizationStats.markGoalMixinLoaded();
        }
        Mob self = (Mob) (Object) this;
        if (EntityThrottleHandler.shouldSkipGoalAI(self)) {
            OptimizationStats.recordGoalStepSkipped();
            ci.cancel();
        }
    }
}
