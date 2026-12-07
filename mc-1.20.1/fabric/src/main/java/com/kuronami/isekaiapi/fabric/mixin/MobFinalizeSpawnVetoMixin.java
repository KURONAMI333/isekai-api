package com.kuronami.isekaiapi.fabric.mixin;

import com.kuronami.isekaiapi.fabric.IsekaiSpawnCancellable;
import com.kuronami.isekaiapi.impl.MobSpawnScope;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.SpawnGroupData;
import net.minecraft.world.level.ServerLevelAccessor;
import org.jetbrains.annotations.ApiStatus;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Fabric counterpart of NeoForge's {@code MobSpawnVetoHandler}: enforce a
 * worldshape's mob exclusions on spawn paths that never read a biome spawn list
 * (patrols, spawners, structures). Vanilla calls {@code Mob#finalizeSpawn} for
 * every one of those paths before the mob enters the level, so the veto sits at
 * its HEAD: an excluded type is marked {@link IsekaiSpawnCancellable} and the
 * level's {@code addFreshEntity} mixins discard it. Only the exclusion half of a
 * rule applies here (weights and additions are meaningless without a list), and
 * the {@link MobSpawnScope#isEmpty()} fast check keeps this off the hot path of
 * a server with no mob rules.
 * @since 3.1.0
 */
@ApiStatus.Internal
@Mixin(Mob.class)
public abstract class MobFinalizeSpawnVetoMixin implements IsekaiSpawnCancellable {

    private boolean isekai$spawnCancelled;

    @Override
    public boolean isekai$isSpawnCancelled() {
        return isekai$spawnCancelled;
    }

    @Override
    public void isekai$markSpawnCancelled() {
        isekai$spawnCancelled = true;
    }

    @Inject(method = "finalizeSpawn", at = @At("HEAD"), cancellable = true)
    private void isekai$vetoExcludedSpawn(ServerLevelAccessor accessor,
                                          DifficultyInstance difficulty,
                                          MobSpawnType spawnType,
                                          SpawnGroupData spawnGroupData,
                                          CompoundTag spawnTag,
                                          CallbackInfoReturnable<SpawnGroupData> cir) {
        if (MobSpawnScope.isEmpty() || accessor == null) return;
        ServerLevel level = accessor.getLevel();
        if (level == null) return;
        Mob self = (Mob) (Object) this;
        if (!MobSpawnScope.isRemoved(level.dimension(), level.getBiome(self.blockPosition()),
                self.getType())) {
            return;
        }
        isekai$markSpawnCancelled();
        cir.setReturnValue(spawnGroupData);
    }
}
