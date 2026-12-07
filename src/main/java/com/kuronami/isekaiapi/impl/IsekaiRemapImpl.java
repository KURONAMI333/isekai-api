package com.kuronami.isekaiapi.impl;

import com.kuronami.isekaiapi.IsekaiApi;
import com.kuronami.isekaiapi.api.query.DimensionProfile;
import com.kuronami.isekaiapi.api.remap.IsekaiRemap;
import com.kuronami.isekaiapi.api.remap.LayeredDescriptor;
import com.kuronami.isekaiapi.api.remap.Scope;
import com.kuronami.isekaiapi.api.remap.WorldshapeDescriptor;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.dimension.DimensionType;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;
import org.jetbrains.annotations.ApiStatus;

/**
 * Concurrent in-memory registry of consumer-declared worldshape descriptors. A dimension can
 * hold more than one single-layer descriptor: selectable world types share a dimension key
 * (e.g. {@code minecraft:overworld}) while shipping a different {@code dimension_type}, so the
 * descriptors are keyed by {@link com.kuronami.isekaiapi.api.remap.Scope} within a dimension
 * and the active one is chosen from the level's actual dimension type at read time.
 *
 * <p>Layered declarations follow the same model: {@code multiLayer} is nested by dimension key
 * and {@link Scope}, so a {@code sky_world:sky} stack and a {@code frozen_world:frozen} stack
 * for {@code minecraft:overworld} coexist. {@link #getActiveLayers(ResourceKey)} chooses one
 * whole stack with the single-layer rule (restricted over unrestricted, then priority) and never
 * filters individual layers, so a stack's seams always stay intact.
 *
 * <p>Same-scope single-layer declarations keep the pre-3.0.0 tie rule (higher {@link
 * WorldshapeDescriptor#priority()} wins, equal or higher replaces); a layered declaration
 * replaces that scope's stack because one file is always one stack. Declarations with different
 * scopes coexist; {@link #getActiveDescriptor(ResourceKey)} returns the one whose scope accepts
 * the level's dimension type, preferring a restricted descriptor over an unrestricted one and,
 * among equals, the higher priority.
 *
 * <p>Reads are O(1) via the two ConcurrentHashMaps (selection is O(declarations per dimension));
 * writes copy the per-dimension list, so readers always see an immutable snapshot. The maps
 * are the canonical store backing both the Java {@link IsekaiRemap} API and the JSON
 * reload pipeline ({@link com.kuronami.isekaiapi.lifecycle.IsekaiReloadListener}).
 *
 * <p>Actual chunk-gen effect of declared descriptors flows through NeoForge biome /
 * structure modifiers ({@link com.kuronami.isekaiapi.biomemodifier.ApplyWorldshapeBiomeModifier}
 * and {@link com.kuronami.isekaiapi.structuremodifier.ApplyWorldshapeStructureModifier}) — this
 * class only owns the registry, not the application.
 */
@ApiStatus.Internal
public final class IsekaiRemapImpl implements IsekaiRemap {

    private final Map<ResourceKey<Level>, List<WorldshapeDescriptor>> singleLayer = new ConcurrentHashMap<>();
    /**
     * Layered stacks nested by dimension then scope. The inner map is an unmodifiable
     * insertion-ordered copy, so equal priorities keep declaration order when a stack is chosen.
     */
    private final Map<ResourceKey<Level>, Map<Scope, List<LayeredDescriptor>>> multiLayer =
            new ConcurrentHashMap<>();

    /**
     * Guards every mutator together with the rebuild of {@link #declaredDimensions}, so a
     * rebuild can never publish a set that predates the write it races with. Reads of
     * {@code declaredDimensions} take no lock.
     */
    private final Object declaredLock = new Object();

    /** Immutable union of both map key sets, rebuilt on every mutation. */
    private volatile Set<ResourceKey<Level>> declaredDimensions = Set.of();

    @Override
    public void declareWorldshape(WorldshapeDescriptor descriptor) {
        synchronized (declaredLock) {
            singleLayer.compute(descriptor.dimension(), (k, existing) -> {
                List<WorldshapeDescriptor> current = existing == null ? List.of() : existing;
                int index = indexOfScope(current, descriptor);
                if (index < 0) {
                    List<WorldshapeDescriptor> next = new ArrayList<>(current.size() + 1);
                    next.addAll(current);
                    next.add(descriptor);
                    IsekaiApi.LOGGER.info("[Isekai] declareWorldshape: dim={}, range={}, priority={}",
                            descriptor.dimension(), descriptor.playableRange(), descriptor.priority());
                    return List.copyOf(next);
                }

                WorldshapeDescriptor sameScope = current.get(index);
                if (sameScope.priority() > descriptor.priority()) {
                    IsekaiApi.LOGGER.warn(
                            "[Isekai] Skipping declareWorldshape for {}: existing priority {} > new priority {}",
                            descriptor.dimension(), sameScope.priority(), descriptor.priority());
                    return current;
                }
                IsekaiApi.LOGGER.warn(
                        "[Isekai] Replacing single-layer descriptor for {} (priority {} -> {})",
                        descriptor.dimension(), sameScope.priority(), descriptor.priority());
                List<WorldshapeDescriptor> next = new ArrayList<>(current);
                next.set(index, descriptor);
                return List.copyOf(next);
            });
            rebuildDeclaredDimensions();
        }
    }

    @Override
    public void declareLayeredWorldshape(ResourceKey<Level> dimension,
                                          List<LayeredDescriptor> layers) {
        Objects.requireNonNull(dimension, "dimension");
        if (layers == null || layers.isEmpty()) {
            throw new IllegalArgumentException("layered_worldshape: layers must not be empty");
        }
        // The stack's scope is the file's dimension plus the head layer's required types. Layers
        // in one stack describe one world, so a differing scope is a malformed file; keep the
        // head's restriction rather than dropping individual layers and leaving seam holes.
        Scope headScope = layers.get(0).descriptor().scope();
        for (LayeredDescriptor layer : layers) {
            if (!layer.descriptor().scope().equals(headScope)) {
                IsekaiApi.LOGGER.warn(
                        "[Isekai] declareLayeredWorldshape: dim={} layers declare differing scopes;"
                        + " using the first ({}) for selection", dimension, headScope);
                break;
            }
        }
        Scope stackScope = new Scope(dimension, headScope.requiredDimensionTypes());
        List<LayeredDescriptor> stack = List.copyOf(layers);

        synchronized (declaredLock) {
            multiLayer.compute(dimension, (k, existing) -> {
                Map<Scope, List<LayeredDescriptor>> next = existing == null
                        ? new LinkedHashMap<>()
                        : new LinkedHashMap<>(existing);
                next.put(stackScope, stack);
                return Collections.unmodifiableMap(next);
            });
            rebuildDeclaredDimensions();
        }
        IsekaiApi.LOGGER.info("[Isekai] declareLayeredWorldshape: dim={}, scope={}, layers={}",
                dimension, stackScope.requiredDimensionTypes(), layers.size());
    }

    @Override
    public void updateWorldshape(ResourceKey<Level> dimension, WorldshapeDescriptor newDescriptor) {
        synchronized (declaredLock) {
            singleLayer.compute(dimension, (k, existing) -> {
                List<WorldshapeDescriptor> current = existing == null ? List.of() : existing;
                int index = indexOfScope(current, newDescriptor);
                if (index < 0) {
                    List<WorldshapeDescriptor> next = new ArrayList<>(current.size() + 1);
                    next.addAll(current);
                    next.add(newDescriptor);
                    return List.copyOf(next);
                }
                List<WorldshapeDescriptor> next = new ArrayList<>(current);
                next.set(index, newDescriptor);
                return List.copyOf(next);
            });
            rebuildDeclaredDimensions();
        }
        IsekaiApi.LOGGER.info("[Isekai] updateWorldshape: dim={}", dimension);
    }

    @Override
    public void removeWorldshape(ResourceKey<Level> dimension) {
        synchronized (declaredLock) {
            singleLayer.remove(dimension);
            multiLayer.remove(dimension);
            rebuildDeclaredDimensions();
        }
        IsekaiApi.LOGGER.info("[Isekai] removeWorldshape: dim={}", dimension);
    }

    /**
     * Withdraw only the single-layer declaration matching {@code scope}, leaving other scopes
     * and any layered stacks for the same dimension untouched. Used by {@code IsekaiReloadListener}
     * so deleting or re-scoping one JSON file does not leave a stale entry or wipe a sibling.
     */
    public void removeSingleLayerScope(Scope scope) {
        Objects.requireNonNull(scope, "scope");
        synchronized (declaredLock) {
            singleLayer.computeIfPresent(scope.dimension(), (k, existing) -> {
                List<WorldshapeDescriptor> kept = existing.stream()
                        .filter(d -> !d.scope().equals(scope))
                        .toList();
                return kept.isEmpty() ? null : List.copyOf(kept);
            });
            rebuildDeclaredDimensions();
        }
        IsekaiApi.LOGGER.info("[Isekai] removeSingleLayerScope: dim={}, types={}",
                scope.dimension(), scope.requiredDimensionTypes());
    }

    /**
     * Withdraw only the layered stack matching {@code scope}, leaving other scopes and any
     * single-layer declarations for the same dimension untouched.
     */
    public void removeLayeredScope(Scope scope) {
        Objects.requireNonNull(scope, "scope");
        synchronized (declaredLock) {
            multiLayer.computeIfPresent(scope.dimension(), (k, existing) -> {
                if (!existing.containsKey(scope)) return existing;
                Map<Scope, List<LayeredDescriptor>> next = new LinkedHashMap<>(existing);
                next.remove(scope);
                return next.isEmpty() ? null : Collections.unmodifiableMap(next);
            });
            rebuildDeclaredDimensions();
        }
        IsekaiApi.LOGGER.info("[Isekai] removeLayeredScope: dim={}, types={}",
                scope.dimension(), scope.requiredDimensionTypes());
    }

    @Override
    public Optional<WorldshapeDescriptor> getActiveDescriptor(ResourceKey<Level> dimension) {
        return getActiveDescriptor(dimension, IsekaiRemapImpl::lookupDimensionType);
    }

    /**
     * Package-private seam for tests: {@code typeLookup} returns the level's dimension type, or
     * {@code null} when it cannot be determined (no snapshot / no {@code LevelStem} entry).
     */
    Optional<WorldshapeDescriptor> getActiveDescriptor(
            ResourceKey<Level> dimension,
            Function<ResourceKey<Level>, ResourceKey<DimensionType>> typeLookup) {
        List<WorldshapeDescriptor> candidates = singleLayer.get(dimension);
        if (candidates == null || candidates.isEmpty()) return Optional.empty();

        boolean anyRestricted = candidates.stream()
                .anyMatch(candidate -> !candidate.scope().isUnrestricted());
        if (!anyRestricted) return Optional.of(best(candidates));
        return selectForType(candidates, typeLookup.apply(dimension));
    }

    /**
     * Pick the declaration that governs a level of {@code levelType}.
     *
     * <p>Rules, in order:
     * <ol>
     *   <li>A restricted descriptor whose scope accepts {@code levelType} beats an
     *       unrestricted one; among equals the higher priority wins.</li>
     *   <li>When the type is unknown, an unrestricted descriptor still applies. A lone
     *       restricted descriptor also applies (fail-open, the pre-3.0.0 single-declaration
     *       behaviour).</li>
     *   <li>When the type is unknown and two or more restricted descriptors are declared, the
     *       choice is ambiguous — return empty rather than applying the wrong world's shape.</li>
     * </ol>
     */
    static Optional<WorldshapeDescriptor> selectForType(List<WorldshapeDescriptor> candidates,
                                                        ResourceKey<DimensionType> levelType) {
        List<WorldshapeDescriptor> matched = new ArrayList<>();
        List<WorldshapeDescriptor> unknown = new ArrayList<>();
        for (WorldshapeDescriptor candidate : candidates) {
            if (candidate.scope().isUnrestricted()) {
                matched.add(candidate);
            } else if (levelType == null) {
                unknown.add(candidate);
            } else if (candidate.scope().accepts(levelType)) {
                matched.add(candidate);
            }
        }
        if (!matched.isEmpty()) return Optional.of(best(matched));
        if (unknown.size() == 1) return Optional.of(unknown.get(0));
        return Optional.empty();
    }

    /** Restricted beats unrestricted; otherwise the higher priority wins. Ties keep declaration order. */
    private static WorldshapeDescriptor best(List<WorldshapeDescriptor> candidates) {
        WorldshapeDescriptor best = null;
        for (WorldshapeDescriptor candidate : candidates) {
            if (best == null || isBetter(candidate, best)) best = candidate;
        }
        return best;
    }

    private static boolean isBetter(WorldshapeDescriptor candidate, WorldshapeDescriptor current) {
        boolean candidateUnrestricted = candidate.scope().isUnrestricted();
        boolean currentUnrestricted = current.scope().isUnrestricted();
        if (candidateUnrestricted != currentUnrestricted) return !candidateUnrestricted;
        return candidate.priority() > current.priority();
    }

    private static int indexOfScope(List<WorldshapeDescriptor> descriptors,
                                    WorldshapeDescriptor descriptor) {
        for (int i = 0; i < descriptors.size(); i++) {
            if (descriptors.get(i).scope().equals(descriptor.scope())) return i;
        }
        return -1;
    }

    /** The level's dimension type, or {@code null} when the snapshot has no profile for it. */
    private static ResourceKey<DimensionType> lookupDimensionType(ResourceKey<Level> dimension) {
        var snapshot = IsekaiInternal.currentSnapshot();
        if (snapshot == null) return null;
        return snapshot.dimensionProfile(dimension)
                .map(DimensionProfile::dimensionType)
                .orElse(null);
    }

    @Override
    public List<LayeredDescriptor> getActiveLayers(ResourceKey<Level> dimension) {
        return getActiveLayers(dimension, IsekaiRemapImpl::lookupDimensionType);
    }

    /**
     * Package-private seam for tests: {@code typeLookup} returns the level's dimension type, or
     * {@code null} when it cannot be determined (no snapshot / no {@code LevelStem} entry).
     */
    List<LayeredDescriptor> getActiveLayers(
            ResourceKey<Level> dimension,
            Function<ResourceKey<Level>, ResourceKey<DimensionType>> typeLookup) {
        Map<Scope, List<LayeredDescriptor>> stacks = multiLayer.get(dimension);
        if (stacks == null || stacks.isEmpty()) return List.of();
        return selectScopeForType(stacks, typeLookup.apply(dimension))
                .map(stacks::get)
                .orElse(List.of());
    }

    /**
     * Pick the layered stack that governs a level of {@code levelType}. Same rules as
     * {@link #selectForType(List, ResourceKey)}, applied to the stack's scope:
     * <ol>
     *   <li>A restricted stack whose scope accepts {@code levelType} beats an unrestricted one;
     *       among equals the head layer's priority wins.</li>
     *   <li>When the type is unknown, an unrestricted stack still applies. A lone restricted
     *       stack also applies (fail-open, the pre-3.0.0 single-declaration behaviour).</li>
     *   <li>When the type is unknown and two or more restricted stacks are declared, the choice
     *       is ambiguous — return empty rather than applying the wrong world's stack.</li>
     * </ol>
     */
    static Optional<Scope> selectScopeForType(Map<Scope, List<LayeredDescriptor>> stacks,
                                              ResourceKey<DimensionType> levelType) {
        List<Scope> matched = new ArrayList<>();
        List<Scope> unknown = new ArrayList<>();
        for (Scope scope : stacks.keySet()) {
            if (scope.isUnrestricted()) {
                matched.add(scope);
            } else if (levelType == null) {
                unknown.add(scope);
            } else if (scope.accepts(levelType)) {
                matched.add(scope);
            }
        }
        if (!matched.isEmpty()) return Optional.of(bestScope(matched, stacks));
        if (unknown.size() == 1) return Optional.of(unknown.get(0));
        return Optional.empty();
    }

    /** Restricted beats unrestricted; otherwise the higher head-layer priority wins. Ties keep declaration order. */
    private static Scope bestScope(Collection<Scope> scopes,
                                   Map<Scope, List<LayeredDescriptor>> stacks) {
        Scope best = null;
        int bestPriority = Integer.MIN_VALUE;
        boolean bestRestricted = false;
        for (Scope scope : scopes) {
            List<LayeredDescriptor> stack = stacks.get(scope);
            int priority = stack.get(0).descriptor().priority();
            boolean restricted = !scope.isUnrestricted();
            if (best == null
                    || (restricted && !bestRestricted)
                    || (restricted == bestRestricted && priority > bestPriority)) {
                best = scope;
                bestPriority = priority;
                bestRestricted = restricted;
            }
        }
        return best;
    }

    @Override
    public Optional<WorldshapeDescriptor> getDescriptorAt(ResourceKey<Level> dimension, int y) {
        List<LayeredDescriptor> layers = getActiveLayers(dimension);
        if (!layers.isEmpty()) {
            return LayerResolver.resolveByY(layers, y);
        }
        return getActiveDescriptor(dimension);
    }

    @Override
    public Optional<WorldshapeDescriptor> getDescriptorAt(ResourceKey<Level> dimension,
                                                           int x, int y, int z) {
        List<LayeredDescriptor> layers = getActiveLayers(dimension);
        if (!layers.isEmpty()) {
            // Half-open [minY, maxY) bands, with each layer's TransitionRule applied at the
            // seam it owns. A position in a gap — authored or TransitionRule.Gap-derived —
            // resolves to no descriptor.
            return LayerResolver.resolve(layers, x, y, z);
        }
        return getActiveDescriptor(dimension);
    }

    @Override
    public Set<ResourceKey<Level>> getDeclaredDimensions() {
        return declaredDimensions;
    }

    /**
     * Republish the union of both key sets. Callers hold {@link #declaredLock}; the field is
     * volatile so readers see a fully built immutable set or the previous one, never a
     * half-filled collection.
     */
    private void rebuildDeclaredDimensions() {
        Set<ResourceKey<Level>> all = new HashSet<>(singleLayer.keySet());
        all.addAll(multiLayer.keySet());
        declaredDimensions = Set.copyOf(all);
    }

    /** Scopes with a single-layer declaration for {@code dimension}, in declaration order. Diagnostics only. */
    public List<Scope> singleLayerScopes(ResourceKey<Level> dimension) {
        List<WorldshapeDescriptor> descriptors = singleLayer.get(dimension);
        if (descriptors == null) return List.of();
        return descriptors.stream().map(WorldshapeDescriptor::scope).toList();
    }

    /** Scopes of the layered stacks declared for {@code dimension}, in declaration order. Diagnostics only. */
    public List<Scope> layeredScopes(ResourceKey<Level> dimension) {
        Map<Scope, List<LayeredDescriptor>> stacks = multiLayer.get(dimension);
        return stacks == null ? List.of() : List.copyOf(stacks.keySet());
    }

    /**
     * Drop every declaration (single-layer and layered). Called at server stop via
     * {@link IsekaiInternal#clearDeclarations()} so Java-side declarations don't bleed into
     * the next world. JSON-sourced declarations are re-applied on the next reload, so this
     * is a full reset of the in-memory registry rather than a selective purge.
     */
    public void clearAll() {
        int cleared = singleLayer.values().stream().mapToInt(List::size).sum()
                + multiLayer.values().stream().mapToInt(Map::size).sum();
        synchronized (declaredLock) {
            singleLayer.clear();
            multiLayer.clear();
            rebuildDeclaredDimensions();
        }
        if (cleared > 0) {
            IsekaiApi.LOGGER.debug("[Isekai] cleared {} worldshape declaration(s) on shutdown", cleared);
        }
    }
}
