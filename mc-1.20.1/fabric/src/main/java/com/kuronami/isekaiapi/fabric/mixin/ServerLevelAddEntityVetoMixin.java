package com.kuronami.isekaiapi.fabric.mixin;

import com.kuronami.isekaiapi.fabric.IsekaiSpawnCancellable;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import org.jetbrains.annotations.ApiStatus;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Refuses admission to mobs marked by {@link MobFinalizeSpawnVetoMixin}. Every
 * level-side entry point funnels through {@code addFreshEntity} here —
 * {@code addFreshEntityWithPassengers} streams the vehicle and its passengers
 * through it one by one — so one HEAD guard covers direct spawns, patrols,
 * spawners and structure spawns alike. A marked entity is discarded before it
 * ever joins the level.
 * @since 3.1.0
 */
@ApiStatus.Internal
@Mixin(ServerLevel.class)
public abstract class ServerLevelAddEntityVetoMixin {

    @Inject(method = "addFreshEntity", at = @At("HEAD"), cancellable = true)
    private void isekai$refuseVetoedSpawn(Entity entity, CallbackInfoReturnable<Boolean> cir) {
        if (entity instanceof IsekaiSpawnCancellable cancellable
                && cancellable.isekai$isSpawnCancelled()) {
            entity.discard();
            cir.setReturnValue(false);
        }
    }
}
