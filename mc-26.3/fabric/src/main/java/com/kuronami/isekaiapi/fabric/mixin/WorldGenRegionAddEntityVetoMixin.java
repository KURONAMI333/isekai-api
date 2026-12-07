package com.kuronami.isekaiapi.fabric.mixin;

import com.kuronami.isekaiapi.fabric.IsekaiSpawnCancellable;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.world.entity.Entity;
import org.jetbrains.annotations.ApiStatus;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * World-generation twin of {@link ServerLevelAddEntityVetoMixin}: mobs spawned
 * while a chunk is being generated (structure pieces, initial populations) are
 * admitted through the {@link WorldGenRegion}, whose {@code addFreshEntity}
 * streams passengers through it the same way, so a marked entity must be
 * refused here as well or chunk-generation spawns would slip past the veto.
 * @since 3.1.0
 */
@ApiStatus.Internal
@Mixin(WorldGenRegion.class)
public abstract class WorldGenRegionAddEntityVetoMixin {

    @Inject(method = "addFreshEntity", at = @At("HEAD"), cancellable = true)
    private void isekai$refuseVetoedSpawn(Entity entity, CallbackInfoReturnable<Boolean> cir) {
        if (entity instanceof IsekaiSpawnCancellable cancellable
                && cancellable.isekai$isSpawnCancelled()) {
            entity.discard();
            cir.setReturnValue(false);
        }
    }
}
