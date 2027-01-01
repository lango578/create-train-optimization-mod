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
 *
 * Opt-1 把远距 Mob 整刻降到 1/N；本注入再对"放行刻"内部把 serverAiStep
 * （goalSelector/targetSelector 评估，含 Villager.customServerAiStep 等覆盖）按
 * (gameTime + id) % goal_skip 相位降频——移动/travel 不受影响，只推迟决策。
 * 毫秒依据：j220 同场 serverAiStep 1,300ms + GoalSelector.tick 964ms/240s；
 * 伙伴 T2 车站 serverAiStep 532ms（含村民 472ms）。Boss/Warden/骑乘/命名/发光/
 * 黑名单命名空间/近场实体一律豁免（门卫与 Opt-1 共享距离与名单）。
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
