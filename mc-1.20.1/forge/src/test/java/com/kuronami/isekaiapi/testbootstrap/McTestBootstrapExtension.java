package com.kuronami.isekaiapi.testbootstrap;

import com.kuronami.isekaiapi.api.registry.IsekaiRegistries;
import com.kuronami.isekaiapi.registry.IsekaiRegistrationTable;
import com.kuronami.isekaiapi.registry.IsekaiSpiTypes;
import com.mojang.serialization.Lifecycle;
import net.minecraft.SharedConstants;
import net.minecraft.core.MappedRegistry;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.Bootstrap;
import org.junit.jupiter.api.extension.BeforeAllCallback;
import org.junit.jupiter.api.extension.ExtensionContext;

import java.util.HashMap;
import java.util.Map;
import java.util.function.Supplier;

/**
 * Plain-JUnit stand-in for the ModDevGradle unit-test environment: sets the game
 * version, registers Isekai's types into the vanilla registries and its five SPI
 * registries, installs the SPI suppliers, then bootstraps vanilla. Auto-detected
 * via {@code META-INF/services} + {@code junit-platform.properties}.
 */
public final class McTestBootstrapExtension implements BeforeAllCallback {

    private static boolean done;
    private static final Map<ResourceLocation, MappedRegistry<?>> SPI = new HashMap<>();

    @Override
    public synchronized void beforeAll(ExtensionContext context) {
        if (done) {
            return;
        }
        done = true;
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();

        spi(IsekaiRegistries.SPATIAL_PREDICATE_TYPE);
        spi(IsekaiRegistries.REMAP_STRATEGY_TYPE);
        spi(IsekaiRegistries.BIOME_ZONE_TYPE);
        spi(IsekaiRegistries.SURFACE_ANCHOR_TYPE);
        spi(IsekaiRegistries.TRANSITION_RULE_TYPE);

        IsekaiRegistrationTable.registerAll(McTestBootstrapExtension::registerEntry);

        IsekaiSpiTypes.installSpatialPredicateRegistry(
                () -> (Registry) SPI.get(IsekaiRegistries.SPATIAL_PREDICATE_TYPE.location()));
        IsekaiSpiTypes.installRemapStrategyRegistry(
                () -> (Registry) SPI.get(IsekaiRegistries.REMAP_STRATEGY_TYPE.location()));
        IsekaiSpiTypes.installBiomeZoneRegistry(
                () -> (Registry) SPI.get(IsekaiRegistries.BIOME_ZONE_TYPE.location()));
        IsekaiSpiTypes.installSurfaceAnchorRegistry(
                () -> (Registry) SPI.get(IsekaiRegistries.SURFACE_ANCHOR_TYPE.location()));
        IsekaiSpiTypes.installTransitionRuleRegistry(
                () -> (Registry) SPI.get(IsekaiRegistries.TRANSITION_RULE_TYPE.location()));

        // Plain JUnit never runs Forge's block-registration pass, so BlockState
        // caches stay uninitialized and BlockState#isSolid() reads legacySolid=false
        // for every block. Initialize them the way Forge registration does.
        for (net.minecraft.world.level.block.Block block : BuiltInRegistries.BLOCK) {
            block.getStateDefinition().getPossibleStates().forEach(state -> state.initCache());
        }
    }

    /**
     * Plain-JUnit has no datapack reload, so vanilla biome tags are unbound and
     * HolderSet tag codecs throw "Missing tag". Bind the two tags the codec tests
     * reference (is_forest, is_overworld) from the vanilla jar's tag JSON.
     */
    @SuppressWarnings({"unchecked", "rawtypes"})
    private static Registry biomeRegistry() {
        java.util.Optional found = BuiltInRegistries.REGISTRY.getOptional(
                net.minecraft.core.registries.Registries.BIOME.location());
        if (found.isPresent()) {
            return (Registry) found.get();
        }
        for (Registry<?> r : BuiltInRegistries.REGISTRY) {
            if (r.key().equals(net.minecraft.core.registries.Registries.BIOME)) {
                return r;
            }
        }
        throw new IllegalStateException("biome registry not found in meta-registry");
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static void bindVanillaBiomeTags() {
        try {
            Registry biome = biomeRegistry();
            java.lang.reflect.Field tagsField = findField(biome.getClass(), "tags");
            tagsField.setAccessible(true);
            java.util.Map tags = (java.util.Map) tagsField.get(biome);
            if (tags == null) {
                tags = new java.util.HashMap<>();
                tagsField.set(biome, tags);
            }
            bindBiomeTag(biome, tags, "minecraft:is_forest", new java.util.HashSet<>());
            bindBiomeTag(biome, tags, "minecraft:is_overworld", new java.util.HashSet<>());
        } catch (Throwable e) {
            // Non-fatal while diagnosing lookup: print and continue so tests still run.
            System.err.println("WARN biome tag binding skipped: " + e);
            e.printStackTrace();
        }
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static void bindBiomeTag(Registry biome, java.util.Map tags, String id, java.util.Set<String> visiting)
            throws Exception {
        net.minecraft.tags.TagKey<net.minecraft.world.level.biome.Biome> tagKey =
                net.minecraft.tags.TagKey.create(net.minecraft.core.registries.Registries.BIOME,
                        new ResourceLocation(id));
        if (tags.containsKey(tagKey) || !visiting.add(id)) {
            return;
        }
        String path = id.substring(id.indexOf(':') + 1);
        String json;
        try (java.io.InputStream in = McTestBootstrapExtension.class
                .getResourceAsStream("/data/minecraft/tags/worldgen/biome/" + path + ".json")) {
            if (in == null) {
                throw new IllegalStateException("tag resource not found: " + path);
            }
            json = new String(in.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8);
        }
        com.google.gson.JsonObject root = com.google.gson.JsonParser.parseString(json).getAsJsonObject();
        java.util.List holders = new java.util.ArrayList<>();
        for (com.google.gson.JsonElement el : root.getAsJsonArray("values")) {
            String value = el.isJsonObject() ? el.getAsJsonObject().get("id").getAsString() : el.getAsString();
            if (value.startsWith("#")) {
                String ref = value.substring(1);
                bindBiomeTag(biome, tags, ref, visiting);
                net.minecraft.tags.TagKey<net.minecraft.world.level.biome.Biome> refKey =
                        net.minecraft.tags.TagKey.create(net.minecraft.core.registries.Registries.BIOME,
                                new ResourceLocation(ref));
                ((net.minecraft.core.HolderSet) tags.get(refKey)).stream().forEach(holders::add);
            } else {
                var key = net.minecraft.resources.ResourceKey.create(
                        net.minecraft.core.registries.Registries.BIOME, new ResourceLocation(value));
                biome.getHolder(key).ifPresent(holders::add);
            }
        }
        net.minecraft.core.HolderSet.Named holderSet = newNamed(biome, tagKey);
        holderSet.bind(holders);
        tags.put(tagKey, holderSet);
        visiting.remove(id);
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static net.minecraft.core.HolderSet.Named newNamed(Object owner, Object key) throws Exception {
        Class<?> namedClass = Class.forName("net.minecraft.core.HolderSet$Named");
        java.lang.reflect.Constructor<?> ctor = namedClass.getDeclaredConstructor(
                net.minecraft.core.HolderOwner.class, net.minecraft.tags.TagKey.class);
        ctor.setAccessible(true);
        return (net.minecraft.core.HolderSet.Named) ctor.newInstance(owner, key);
    }

    @SuppressWarnings("unchecked")
    private static <T> MappedRegistry<T> spi(ResourceKey<? extends Registry<T>> key) {
        return (MappedRegistry<T>) SPI.computeIfAbsent(key.location(),
                loc -> new MappedRegistry<>((ResourceKey) key, Lifecycle.experimental()));
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static <T> void registerEntry(ResourceKey<? extends Registry<?>> registry, String id, Supplier<T> value) {
        MappedRegistry target = SPI.get(registry.location());
        boolean ours = target != null;
        if (!ours) {
            target = (MappedRegistry) BuiltInRegistries.REGISTRY.getOptional(registry.location())
                    .orElseThrow(() -> new IllegalStateException("no registry for " + registry.location()));
        }
        ResourceKey<Object> key = ResourceKey.create((ResourceKey) registry,
                new ResourceLocation("isekai_api", id));
        if (ours) {
            target.register(key, value.get(), Lifecycle.stable());
            return;
        }
        // Forge wraps vanilla registries in NamespacedWrapper and locks them
        // after bootstrap; unlock wrapper + delegate just for this registration.
        java.util.List<Object[]> toggles = new java.util.ArrayList<>();
        unlockRegistry(target, toggles);
        try {
            try {
                target.createIntrusiveHolder(key);
            } catch (Throwable ignored) {
                // No intrusive-holder cache on this registry (or method absent): plain register below.
            }
            target.register(key, value.get(), Lifecycle.stable());
        } finally {
            for (Object[] t : toggles) {
                try {
                    ((java.lang.reflect.Field) t[0]).setBoolean(t[1], (Boolean) t[2]);
                } catch (Throwable ignored) {
                }
            }
        }
    }

    /** Reflectively unfreeze a (possibly Forge-wrapped) registry; records fields to restore. */
    private static void unlockRegistry(Object registry, java.util.List<Object[]> toggles) {
        try {
            java.lang.reflect.Field frozen = findField(registry.getClass(), "frozen");
            frozen.setAccessible(true);
            toggles.add(new Object[] {frozen, registry, frozen.getBoolean(registry)});
            frozen.setBoolean(registry, false);
        } catch (Throwable ignored) {
        }
        for (Class<?> c = registry.getClass(); c != null; c = c.getSuperclass()) {
            for (java.lang.reflect.Field f : c.getDeclaredFields()) {
                if (f.getType() == boolean.class && f.getName().toLowerCase().contains("lock")) {
                    try {
                        f.setAccessible(true);
                        toggles.add(new Object[] {f, registry, f.getBoolean(registry)});
                        f.setBoolean(registry, false);
                    } catch (Throwable ignored) {
                    }
                }
            }
        }
        // Forge NamespacedWrapper keeps the real registry in a delegate field.
        try {
            java.lang.reflect.Field delegate = findField(registry.getClass(), "delegate");
            delegate.setAccessible(true);
            Object inner = delegate.get(registry);
            if (inner != null && inner != registry) {
                unlockRegistry(inner, toggles);
            }
        } catch (Throwable ignored) {
        }
    }

    private static void setFrozen(MappedRegistry<?> registry, boolean frozen) {
        try {
            java.lang.reflect.Field f = findField(registry.getClass(), "frozen");
            f.setAccessible(true);
            f.setBoolean(registry, frozen);
        } catch (Throwable e) {
            throw new IllegalStateException("cannot toggle frozen on " + registry.key(), e);
        }
    }

    private static java.lang.reflect.Field findField(Class<?> type, String name) throws NoSuchFieldException {
        for (Class<?> c = type; c != null; c = c.getSuperclass()) {
            try {
                return c.getDeclaredField(name);
            } catch (NoSuchFieldException ignored) {
            }
        }
        throw new NoSuchFieldException(name);
    }
}
