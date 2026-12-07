package com.kuronami.isekaiapi.mixin;

import com.kuronami.isekaiapi.impl.MobSpawnScope;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.util.RandomSource;
import net.minecraft.util.random.WeightedList;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.NaturalSpawner;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.MobSpawnSettings;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

import java.util.List;

/**
 * Applies the per-(dimension, biome) mob spawn rule to the initial creature population of a
 * newly generated chunk.
 *
 * <p>{@code NaturalSpawner#spawnMobsForChunkGeneration} reads the spawn settings from the
 * {@code NATURAL_MOB_SPAWNS} environment attribute at the method's {@link BlockPos}, so it
 * bypasses the {@code mobsAt} hook entirely. This redirects that {@code getMobsToSpawn} call:
 * the enclosing method carries a {@link ServerLevelAccessor} and the position, so the
 * generating level's dimension and the biome at that position are available, and the creature
 * list is scoped before the probability loop picks from it.
 *
 * <p>This is the chunk-generation path only. Ordinary spawning after a chunk exists goes
 * through {@code mobsAt} and {@code NaturalSpawnerMobsAtMixin}.
 */
@Mixin(NaturalSpawner.class)
public abstract class NaturalSpawnerChunkGenerationMixin {

    @Redirect(
            method = "spawnMobsForChunkGeneration",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/world/level/biome/MobSpawnSettings;getMobsToSpawn(Lnet/minecraft/world/entity/MobCategory;)Lnet/minecraft/util/random/WeightedList;"))
    private static WeightedList<MobSpawnSettings.SpawnerData> isekai$scopeChunkGenerationMobs(
            MobSpawnSettings settings,
            MobCategory category,
            ServerLevelAccessor levelAccessor,
            BlockPos pos,
            ChunkPos chunkPos,
            RandomSource random) {
        WeightedList<MobSpawnSettings.SpawnerData> original = settings.getMobsToSpawn(category);
        if (MobSpawnScope.isEmpty()) return original;
        Holder<Biome> biome = levelAccessor.getLevel().getBiome(pos);
        List<net.minecraft.util.random.Weighted<MobSpawnSettings.SpawnerData>> scoped = MobSpawnScope.apply(
                levelAccessor.getLevel().dimension(), biome, category, original.unwrap());
        return scoped == original.unwrap() ? original : WeightedList.of(scoped);
    }
}
