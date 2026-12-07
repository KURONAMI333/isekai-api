package com.kuronami.isekaiapi.fabric.mixin;

import net.minecraft.util.random.WeightedRandomList;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.level.biome.MobSpawnSettings;
import org.jetbrains.annotations.ApiStatus;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import java.util.Map;

/**
 * Read access to the mob spawn bundles the vanilla getters do not expose as a
 * whole (the per-category spawner map and the entity spawn-cost map). The edit
 * sink seeds its working copies from these so a flush can rebuild the settings
 * without dropping entries it never touched.
 */
@ApiStatus.Internal
@Mixin(MobSpawnSettings.class)
public interface MobSpawnSettingsAccessor {

    @Accessor("spawners")
    Map<MobCategory, WeightedRandomList<MobSpawnSettings.SpawnerData>> isekai$spawners();

    @Accessor("mobSpawnCosts")
    Map<EntityType<?>, MobSpawnSettings.MobSpawnCost> isekai$mobSpawnCosts();
}
