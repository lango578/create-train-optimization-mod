package com.createtrain.optimization.mixin;

import com.createtrain.optimization.runtime.OptimizationStats;
import net.neoforged.neoforge.client.extensions.common.ClientExtensionsManager;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

import java.util.Map;

/**
 * Guards against the intermittent NeoForge/Registrate parallel-loading race where the
 * exact same client extension class (e.g. Create's {@code BeltBlock$RenderProperties})
 * gets registered twice for the same block/item, throwing {@code IllegalStateException}.
 * Checks {@code get(key)} before {@code put} so the original first-registered instance
 * is preserved intact; genuine cross-mod conflicts with different classes still throw.
 */
@Mixin(value = ClientExtensionsManager.class, remap = false)
public abstract class ClientExtensionsDuplicateGuardMixin {
    private static final Logger CREATETRAIN$LOGGER = LoggerFactory.getLogger("CreateTrainOptimization-RegGuard");

    @Redirect(
            method = "register",
            at = @At(
                    value = "INVOKE",
                    target = "Ljava/util/Map;put(Ljava/lang/Object;Ljava/lang/Object;)Ljava/lang/Object;"
            ),
            require = 0
    )
    private static Object createtrain$guardSameClassDuplicate(Map<Object, Object> target, Object key, Object value) {
        Object existing = target.get(key);
        if (existing != null && value != null && existing.getClass() == value.getClass()) {
            OptimizationStats.recordDuplicateExtensionGuarded();
            CREATETRAIN$LOGGER.warn(
                    "[CreateTrainOptimization] Suppressed duplicate same-class client extension registration for {} ({}), preserving first instance",
                    key, value.getClass().getName());
            return null;
        }
        return target.put(key, value);
    }
}
