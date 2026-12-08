package com.kuronami.isekaiapi.api.injection;

import com.kuronami.isekaiapi.platform.IsekaiPlatforms;
import com.kuronami.isekaiapi.registry.IsekaiDispatch;
import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.resources.ResourceLocation;

import java.util.List;
import java.util.Objects;

/**
 * A condition evaluated once, at server start, that decides whether a
 * {@link WorldgenInjection} declaration applies to the running instance.
 *
 * <p>Predicates are pure data: they are carried by datapack JSON or by Java
 * declarations and evaluated when the injection applier runs — before any
 * level exists. A predicate therefore cannot observe world state; it can only
 * ask what is loaded. The built-in variants are:
 *
 * <ul>
 *   <li>{@code isekai_api:always} — applies unconditionally (the default).</li>
 *   <li>{@code isekai_api:mod_loaded} {@code {mod_id}} — applies when the named
 *       mod is present in the running instance.</li>
 *   <li>{@code isekai_api:not} {@code {predicate}} — negation.</li>
 *   <li>{@code isekai_api:and} {@code {predicates}} — every child must hold
 *       (vacuously true for an empty list).</li>
 *   <li>{@code isekai_api:or} {@code {predicates}} — any child must hold
 *       (false for an empty list).</li>
 * </ul>
 *
 * <p>An injection whose predicate does not hold is skipped entirely: with no
 * active declarations the applier leaves vanilla worldgen untouched.
 * @since 3.1.0
 */
public sealed interface LoadPredicate
        permits LoadPredicate.Always, LoadPredicate.ModLoaded, LoadPredicate.Not,
        LoadPredicate.And, LoadPredicate.Or {

    /** Evaluate this predicate against the running instance. @since 3.1.0 */
    boolean test();

    /** The unconditional predicate; the default wherever one is optional. @since 3.1.0 */
    LoadPredicate ALWAYS = new Always();

    private static String loadPredicatePath(LoadPredicate value) {
        if (value instanceof Always) return "always";
        if (value instanceof ModLoaded) return "mod_loaded";
        if (value instanceof Not) return "not";
        if (value instanceof And) return "and";
        if (value instanceof Or) return "or";
        throw new IllegalArgumentException("unknown LoadPredicate: " + value);
    }

    /** Dispatching codec keyed on the {@code "type"} field. @since 3.1.0 */
    Codec<LoadPredicate> CODEC = IsekaiDispatch.lazyCodec(() -> IsekaiDispatch.TYPE_ID.<LoadPredicate>dispatch(
            "type",
            value -> new ResourceLocation("isekai_api", loadPredicatePath(value)),
            id -> switch (id.getPath()) {
                case "always" -> Always.MAP_CODEC.codec();
                case "mod_loaded" -> ModLoaded.MAP_CODEC.codec();
                case "not" -> Not.MAP_CODEC.codec();
                case "and" -> And.MAP_CODEC.codec();
                case "or" -> Or.MAP_CODEC.codec();
                default -> throw new IllegalArgumentException(
                        "Unknown LoadPredicate type '" + id + "'. Known types: "
                                + "[isekai_api:always, isekai_api:mod_loaded, isekai_api:not, "
                                + "isekai_api:and, isekai_api:or]");
            }));

    /** Applies unconditionally. @since 3.1.0 */
    record Always() implements LoadPredicate {
        /** Payload codec (no {@code "type"} field). @since 3.1.0 */
        public static final MapCodec<Always> MAP_CODEC = MapCodec.unit(Always::new);

        @Override
        public boolean test() {
            return true;
        }
    }

    /** Applies only when the mod with id {@code modId} is loaded. @since 3.1.0 */
    record ModLoaded(String modId) implements LoadPredicate {
        public ModLoaded {
            Objects.requireNonNull(modId, "modId");
            if (modId.isBlank()) {
                throw new IllegalArgumentException("mod_loaded: mod_id must not be blank");
            }
        }

        /** Payload codec (no {@code "type"} field). @since 3.1.0 */
        public static final MapCodec<ModLoaded> MAP_CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
                Codec.STRING.fieldOf("mod_id").forGetter(ModLoaded::modId))
                .apply(i, ModLoaded::new));

        @Override
        public boolean test() {
            return IsekaiPlatforms.get().isModLoaded(modId);
        }
    }

    /** Applies only when the wrapped predicate does not hold. @since 3.1.0 */
    record Not(LoadPredicate predicate) implements LoadPredicate {
        public Not {
            Objects.requireNonNull(predicate, "predicate");
        }

        /** Payload codec (no {@code "type"} field). @since 3.1.0 */
        public static final MapCodec<Not> MAP_CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
                LoadPredicate.CODEC.fieldOf("predicate").forGetter(Not::predicate))
                .apply(i, Not::new));

        @Override
        public boolean test() {
            return !predicate.test();
        }
    }

    /** Applies only when every child predicate holds. @since 3.1.0 */
    record And(List<LoadPredicate> predicates) implements LoadPredicate {
        public And {
            predicates = List.copyOf(predicates);
        }

        /** Payload codec (no {@code "type"} field). @since 3.1.0 */
        public static final MapCodec<And> MAP_CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
                LoadPredicate.CODEC.listOf().fieldOf("predicates").forGetter(And::predicates))
                .apply(i, And::new));

        @Override
        public boolean test() {
            return predicates.stream().allMatch(LoadPredicate::test);
        }
    }

    /** Applies when at least one child predicate holds. @since 3.1.0 */
    record Or(List<LoadPredicate> predicates) implements LoadPredicate {
        public Or {
            predicates = List.copyOf(predicates);
        }

        /** Payload codec (no {@code "type"} field). @since 3.1.0 */
        public static final MapCodec<Or> MAP_CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
                LoadPredicate.CODEC.listOf().fieldOf("predicates").forGetter(Or::predicates))
                .apply(i, Or::new));

        @Override
        public boolean test() {
            return predicates.stream().anyMatch(LoadPredicate::test);
        }
    }
}
