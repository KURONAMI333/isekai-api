package com.kuronami.isekaiapi.platform.neoforge;

import com.kuronami.isekaiapi.IsekaiApi;
import com.kuronami.isekaiapi.api.registry.IsekaiRegistries;
import com.kuronami.isekaiapi.biomemodifier.IsekaiBiomeModifiers;
import com.kuronami.isekaiapi.registry.IsekaiRegistrationTable;
import com.kuronami.isekaiapi.registry.IsekaiSpiTypes;
import com.kuronami.isekaiapi.structuremodifier.IsekaiStructureModifiers;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NewRegistryEvent;
import net.neoforged.neoforge.registries.RegistryBuilder;
import org.jetbrains.annotations.ApiStatus;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;

/**
 * NeoForge registration bridge: creates the {@code DeferredRegister}s for every
 * entry in {@link IsekaiRegistrationTable} (the loader-neutral id/order source of
 * truth shared with the Fabric cell) and populates the five SPI registries.
 * Registration ids, order, and log lines match the pre-split single-project build
 * exactly; the NeoForge-only biome/structure modifier registries keep their
 * original positions between the placement-modifier and surface-rule groups.
 */
@ApiStatus.Internal
public final class NeoForgeRegistrations {

    private NeoForgeRegistrations() {}

    public static void register(IEventBus modBus) {
        var registrar = new Registrar();
        IsekaiRegistrationTable.registerAll(registrar);
        registrar.finish(modBus);
    }

    /** {@link IsekaiRegistrationTable.Registrar} over one {@code DeferredRegister} per registry. */
    private static final class Registrar implements IsekaiRegistrationTable.Registrar {

        private final Map<ResourceKey<? extends Registry<?>>, DeferredRegister<?>> registers =
                new LinkedHashMap<>();

        /**
         * Registries as NeoForge creates them. 26.4's {@code DeferredRegister} no longer
         * exposes its {@code Registry} ({@code getRegistry}/{@code makeRegistry} are gone);
         * the same object arrives on {@link NewRegistryEvent}, so it is captured there and the
         * SPI suppliers resolve it lazily.
         */
        private final Map<ResourceKey<? extends Registry<?>>, Registry<?>> liveRegistries =
                new ConcurrentHashMap<>();

        Registrar() {
            put(IsekaiRegistries.SPATIAL_PREDICATE_TYPE,
                    DeferredRegister.create(IsekaiRegistries.SPATIAL_PREDICATE_TYPE, IsekaiApi.MODID));
            put(IsekaiRegistries.REMAP_STRATEGY_TYPE,
                    DeferredRegister.create(IsekaiRegistries.REMAP_STRATEGY_TYPE, IsekaiApi.MODID));
            put(IsekaiRegistries.BIOME_ZONE_TYPE,
                    DeferredRegister.create(IsekaiRegistries.BIOME_ZONE_TYPE, IsekaiApi.MODID));
            put(IsekaiRegistries.SURFACE_ANCHOR_TYPE,
                    DeferredRegister.create(IsekaiRegistries.SURFACE_ANCHOR_TYPE, IsekaiApi.MODID));
            put(IsekaiRegistries.TRANSITION_RULE_TYPE,
                    DeferredRegister.create(IsekaiRegistries.TRANSITION_RULE_TYPE, IsekaiApi.MODID));
            put(Registries.DENSITY_FUNCTION_TYPE,
                    DeferredRegister.create(BuiltInRegistries.DENSITY_FUNCTION_TYPE, IsekaiApi.MODID));
            put(Registries.PLACEMENT_MODIFIER_TYPE,
                    DeferredRegister.create(BuiltInRegistries.PLACEMENT_MODIFIER_TYPE, IsekaiApi.MODID));
            put(Registries.MATERIAL_RULE,
                    DeferredRegister.create(BuiltInRegistries.MATERIAL_RULE_TYPE, IsekaiApi.MODID));
            put(Registries.BIOME_SOURCE,
                    DeferredRegister.create(BuiltInRegistries.BIOME_SOURCE, IsekaiApi.MODID));
            put(Registries.TRUNK_PLACER_TYPE,
                    DeferredRegister.create(BuiltInRegistries.TRUNK_PLACER_TYPE, IsekaiApi.MODID));
            put(Registries.FOLIAGE_PLACER_TYPE,
                    DeferredRegister.create(BuiltInRegistries.FOLIAGE_PLACER_TYPE, IsekaiApi.MODID));
            put(Registries.TREE_DECORATOR_TYPE,
                    DeferredRegister.create(BuiltInRegistries.TREE_DECORATOR_TYPE, IsekaiApi.MODID));
            put(Registries.FEATURE,
                    DeferredRegister.create(BuiltInRegistries.FEATURE_TYPE, IsekaiApi.MODID));
            put(Registries.STRUCTURE_TYPE,
                    DeferredRegister.create(BuiltInRegistries.STRUCTURE_TYPE, IsekaiApi.MODID));
            put(Registries.STRUCTURE_PIECE,
                    DeferredRegister.create(BuiltInRegistries.STRUCTURE_PIECE, IsekaiApi.MODID));
            put(Registries.STRUCTURE_PROCESSOR,
                    DeferredRegister.create(BuiltInRegistries.STRUCTURE_PROCESSOR, IsekaiApi.MODID));
        }

        private void put(ResourceKey<? extends Registry<?>> key, DeferredRegister<?> register) {
            registers.put(key, register);
        }

        @SuppressWarnings("unchecked")
        private <T> DeferredRegister<T> dr(ResourceKey<? extends Registry<T>> key) {
            return (DeferredRegister<T>) registers.get(key);
        }

        private void createRegistries(NewRegistryEvent event) {
            createRegistry(event, IsekaiRegistries.SPATIAL_PREDICATE_TYPE);
            createRegistry(event, IsekaiRegistries.REMAP_STRATEGY_TYPE);
            createRegistry(event, IsekaiRegistries.BIOME_ZONE_TYPE);
            createRegistry(event, IsekaiRegistries.SURFACE_ANCHOR_TYPE);
            createRegistry(event, IsekaiRegistries.TRANSITION_RULE_TYPE);
        }

        private <T> void createRegistry(NewRegistryEvent event,
                                        ResourceKey<? extends Registry<T>> key) {
            liveRegistries.put(key, event.create(new RegistryBuilder<>(key).sync(false)));
        }

        @SuppressWarnings("unchecked")
        private <T> Registry<T> spi(ResourceKey<? extends Registry<T>> key) {
            Registry<T> registry = (Registry<T>) liveRegistries.get(key);
            if (registry == null) {
                throw new IllegalStateException(
                        "no registry for " + key.identifier() + " yet: NewRegistryEvent has not fired");
            }
            return registry;
        }

        @Override
        @SuppressWarnings({"unchecked", "rawtypes"})
        public <T> void register(ResourceKey<? extends Registry<?>> registry, String id, Supplier<T> value) {
            ((DeferredRegister) registers.get(registry)).register(id, value);
        }

        /** Install the SPI suppliers, then register every DeferredRegister in historical order. */
        private void finish(IEventBus modBus) {
            modBus.addListener(NewRegistryEvent.class, this::createRegistries);

            IsekaiSpiTypes.installSpatialPredicateRegistry(
                    () -> spi(IsekaiRegistries.SPATIAL_PREDICATE_TYPE));
            IsekaiSpiTypes.installRemapStrategyRegistry(
                    () -> spi(IsekaiRegistries.REMAP_STRATEGY_TYPE));
            IsekaiSpiTypes.installBiomeZoneRegistry(
                    () -> spi(IsekaiRegistries.BIOME_ZONE_TYPE));
            IsekaiSpiTypes.installSurfaceAnchorRegistry(
                    () -> spi(IsekaiRegistries.SURFACE_ANCHOR_TYPE));
            IsekaiSpiTypes.installTransitionRuleRegistry(
                    () -> spi(IsekaiRegistries.TRANSITION_RULE_TYPE));

            dr(IsekaiRegistries.SPATIAL_PREDICATE_TYPE).register(modBus);
            dr(IsekaiRegistries.REMAP_STRATEGY_TYPE).register(modBus);
            dr(IsekaiRegistries.BIOME_ZONE_TYPE).register(modBus);
            dr(IsekaiRegistries.SURFACE_ANCHOR_TYPE).register(modBus);
            dr(IsekaiRegistries.TRANSITION_RULE_TYPE).register(modBus);

            IsekaiApi.LOGGER.info("[Isekai] SPI type registries created (spatial_predicate, remap_strategy, "
                    + "biome_zone, surface_anchor, transition_rule)");

            dr(Registries.DENSITY_FUNCTION_TYPE).register(modBus);
            IsekaiApi.LOGGER.info("[Isekai] density function types registered: 16 primitives + 6 composers (squeeze, y_envelope, blended_noise, band_density, quarter_negative, sloped_density)");

            dr(Registries.PLACEMENT_MODIFIER_TYPE).register(modBus);
            IsekaiApi.LOGGER.info("[Isekai] placement modifiers registered: surface_relative, fluid_relative, in_block_context, spatial_predicate, scatter, fluid_edge, slope_filter, column_relative, dimension_guard, biome_falloff");

            IsekaiBiomeModifiers.register(modBus);
            IsekaiStructureModifiers.register(modBus);

            dr(Registries.MATERIAL_RULE).register(modBus);
            IsekaiApi.LOGGER.info("[Isekai] surface rule sources registered: worldshape_surface_top, worldshape_default_block, strata, vanilla_overworld_surface, vanilla_nether_surface");

            dr(Registries.BIOME_SOURCE).register(modBus);
            IsekaiApi.LOGGER.info("[Isekai] biome sources registered: rule, climate_zones, override");

            dr(Registries.TRUNK_PLACER_TYPE).register(modBus);
            dr(Registries.FOLIAGE_PLACER_TYPE).register(modBus);
            IsekaiApi.LOGGER.info("[Isekai] tree placers registered: leaning, curved, branching (trunk); sphere, frond, fan, cone, disc, weeping, none (foliage)");

            dr(Registries.TREE_DECORATOR_TYPE).register(modBus);
            IsekaiApi.LOGGER.info("[Isekai] tree decorators registered: attach_to_logs, ground_patch, "
                    + "hang_from_leaves, snow_cap, branch_stubs, broken_top");

            dr(Registries.FEATURE).register(modBus);
            IsekaiApi.LOGGER.info("[Isekai] features registered: cluster, pool");

            dr(Registries.STRUCTURE_TYPE).register(modBus);
            dr(Registries.STRUCTURE_PIECE).register(modBus);
            dr(Registries.STRUCTURE_PROCESSOR).register(modBus);
            IsekaiApi.LOGGER.info("[Isekai] structures registered: assembled, grounded_template (types) + pieces; leaf_distances (processor)");
        }
    }
}
