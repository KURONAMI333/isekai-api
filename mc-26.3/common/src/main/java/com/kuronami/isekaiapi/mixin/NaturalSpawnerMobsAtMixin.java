package com.kuronami.isekaiapi.mixin;

import com.kuronami.isekaiapi.impl.MobSpawnScope;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.random.WeightedList;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.NaturalSpawner;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.MobSpawnSettings;
import net.minecraft.world.level.chunk.ChunkGenerator;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

import java.util.List;

/**
 * Applies the per-(dimension, biome) mob spawn rule to every natural spawn attempt.
 *
 * <p>On 26.3 {@code NaturalSpawner#getRandomSpawnMobAt} delegates to the private
 * {@code mobsAt(ServerLevel, StructureManager, ChunkGenerator, MobCategory, BlockPos)},
 * which returns the nether fortress list before ever reading the biome, and otherwise calls
 * {@code ChunkGenerator#getMobsAt(Level, …)}. The redirect sits on that call — the first point
 * where level and the final list are both in hand — so fortress spawns keep vanilla's list
 * without a special case here. The biome for the scope key resolves from the level at the
 * spawn position, as vanilla's own attribute lookup does.
 *
 * <p>Only a rule-bearing pair is touched; every other spawn pays one map lookup.
 */
@Mixin(NaturalSpawner.class)
public abstract class NaturalSpawnerMobsAtMixin {

    @Redirect(
            method = "mobsAt",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/world/level/chunk/ChunkGenerator;getMobsAt"
                            + "(Lnet/minecraft/world/level/Level;Lnet/minecraft/world/level/StructureManager;"
                            + "Lnet/minecraft/world/entity/MobCategory;Lnet/minecraft/core/BlockPos;)"
                            + "Lnet/minecraft/util/random/WeightedList;"))
    private static WeightedList<MobSpawnSettings.SpawnerData> isekai$scopeMobsAt(
            ChunkGenerator generator,
            Level levelArg,
            StructureManager structureManager,
            MobCategory category,
            BlockPos pos,
            ServerLevel level,
            StructureManager levelStructureManager,
            ChunkGenerator levelGenerator,
            MobCategory levelCategory,
            BlockPos levelPos) {
        WeightedList<MobSpawnSettings.SpawnerData> original =
                generator.getMobsAt(levelArg, structureManager, category, pos);
        if (MobSpawnScope.isEmpty()) return original;
        if (original == null || original.isEmpty()) return original;
        Holder<Biome> target = level.getBiome(pos);
        if (!MobSpawnScope.hasRulesFor(level.dimension(), target)) return original;

        List<net.minecraft.util.random.Weighted<MobSpawnSettings.SpawnerData>> scoped =
                MobSpawnScope.apply(level.dimension(), target, category, original.unwrap());
        return scoped == original.unwrap() ? original : WeightedList.of(scoped);
    }
}
