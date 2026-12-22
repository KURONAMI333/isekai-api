package com.kuronami.isekaiapi.platform.neoforge;

import net.minecraft.core.HolderSet;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.attribute.EnvironmentAttributeMap;
import net.minecraft.world.attribute.EnvironmentAttributes;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeGenerationSettings;
import net.minecraft.world.level.biome.BiomeSpecialEffects;
import net.neoforged.neoforge.common.world.ModifiableBiomeInfo;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.joml.Vector3fc;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

/**
 * Regression gate for the NeoForge biome sink against the real builder (the phase
 * tests use a fake sink, which is how the swapped mob-cost arguments shipped):
 * {@code MobSpawnSettings.Builder.addMobSpawnCost(type, charge, energyBudget)} forwards
 * its arguments as {@code new MobSpawnCost(energyBudget, charge)}, so the sink's
 * {@code addMobCharge(type, charge, energyBudget)} must forward in that order — and the
 * sky/fog/ambient attributes must actually land on the builder's attribute map (26.3
 * exposes them via {@code getAttributes()}; the 26.2 cell no-ops them for lack of the
 * accessor, this cell must not).
 */
class NeoForgeBiomeEditSinkTest {

    @BeforeAll
    static void boot() {
        Bootstrap.bootStrap();
    }

    private static ModifiableBiomeInfo.BiomeInfo.Builder newBuilder() {
        var info = new ModifiableBiomeInfo.BiomeInfo(
                new Biome.ClimateSettings(true, 0.8f, Biome.TemperatureModifier.NONE, 0.4f),
                EnvironmentAttributeMap.EMPTY,
                new BiomeSpecialEffects.Builder().waterColor(0x3F76E4).build(),
                new BiomeGenerationSettings(HolderSet.empty(), List.of()));
        var key = net.minecraft.resources.ResourceKey.create(
                net.minecraft.core.registries.Registries.BIOME,
                net.minecraft.resources.Identifier.parse("minecraft:plains"));
        return ModifiableBiomeInfo.BiomeInfo.Builder.copyOf(key, info);
    }

    @Test
    void mobChargeAndEnergyBudgetAreNotSwapped() {
        var builder = newBuilder();
        var sink = new NeoForgeBiomeEditSink(builder);

        sink.addMobCharge(EntityTypes.PIG, 3.0, 7.0);

        var cost = builder.getMobSpawnSettings().getCost(EntityTypes.PIG);
        assertNotNull(cost, "mob spawn cost was not recorded");
        assertEquals(3.0, cost.charge(), 1e-9, "charge");
        assertEquals(7.0, cost.energyBudget(), 1e-9, "energyBudget");
    }

    @Test
    void skyAndFogColorsLandOnAttributes() {
        var builder = newBuilder();
        var sink = new NeoForgeBiomeEditSink(builder);

        sink.skyColor(0x78A7FF);
        sink.fogColor(0xC0D8FF);
        sink.waterFogColor(0x050533);

        var attrs = builder.getAttributes().build();
        assertVectorEquals(attrs.applyModifier(
                        EnvironmentAttributes.SKY_COLOR, EnvironmentAttributes.SKY_COLOR.defaultValue()),
                0x78A7FF);
        assertVectorEquals(attrs.applyModifier(
                        EnvironmentAttributes.FOG_COLOR, EnvironmentAttributes.FOG_COLOR.defaultValue()),
                0xC0D8FF);
        assertVectorEquals(attrs.applyModifier(
                        EnvironmentAttributes.WATER_FOG_COLOR, EnvironmentAttributes.WATER_FOG_COLOR.defaultValue()),
                0x050533);
    }

    private static void assertVectorEquals(Vector3fc actual, int rgb) {
        Vector3fc expected = net.minecraft.util.ARGB.vector3fFromRGB24(rgb);
        assertEquals(expected.x(), actual.x(), 1e-6);
        assertEquals(expected.y(), actual.y(), 1e-6);
        assertEquals(expected.z(), actual.z(), 1e-6);
    }
}
