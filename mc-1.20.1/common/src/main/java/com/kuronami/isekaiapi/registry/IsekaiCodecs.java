package com.kuronami.isekaiapi.registry;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.DynamicOps;
import com.mojang.serialization.KeyCompressor;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.MapDecoder;
import com.mojang.serialization.MapEncoder;
import com.mojang.serialization.MapLike;
import com.mojang.serialization.RecordBuilder;
import org.jetbrains.annotations.ApiStatus;

import java.util.Objects;
import java.util.Optional;
import java.util.stream.Stream;

/**
 * Strict optional-field codecs for Minecraft 1.20.1 (DFU 6).
 *
 * <p>DFU 6's {@code Codec.optionalFieldOf} is built on {@code MapCodec.orElse}: a
 * present-but-invalid field silently falls back to the default instead of failing,
 * unlike DFU 10 (1.21.x) where only a <em>missing</em> field defaults. These helpers
 * restore the DFU 10 semantics: missing → default, present-but-invalid → decode error,
 * and encoding still omits the field when the value equals the default.
 */
@ApiStatus.Internal
public final class IsekaiCodecs {

    private IsekaiCodecs() {}

    /** Optional field with a default; present-but-invalid input is a decode error. */
    public static <A> MapCodec<A> optionalField(String name, Codec<A> codec, A defaultValue) {
        MapDecoder<A> decoder = new MapDecoder<A>() {
            @Override
            public <T> DataResult<A> decode(DynamicOps<T> ops, MapLike<T> input) {
                T node = input.get(name);
                if (node == null) {
                    return DataResult.success(defaultValue);
                }
                return codec.parse(ops, node);
            }

            @Override
            public <T> KeyCompressor<T> compressor(DynamicOps<T> ops) {
                return new KeyCompressor<>(ops, keys(ops));
            }

            @Override
            public <T> Stream<T> keys(DynamicOps<T> ops) {
                return Stream.of(ops.createString(name));
            }
        };
        MapEncoder<A> encoder = new MapEncoder<A>() {
            @Override
            public <T> RecordBuilder<T> encode(A input, DynamicOps<T> ops, RecordBuilder<T> prefix) {
                if (Objects.equals(input, defaultValue)) {
                    return prefix;
                }
                return prefix.add(name, codec.encodeStart(ops, input)
                        .getOrThrow(true, msg -> {
                            throw new IllegalStateException("encode failed for field '" + name + "': " + msg);
                        }));
            }

            @Override
            public <T> KeyCompressor<T> compressor(DynamicOps<T> ops) {
                return new KeyCompressor<>(ops, keys(ops));
            }

            @Override
            public <T> Stream<T> keys(DynamicOps<T> ops) {
                return Stream.of(ops.createString(name));
            }
        };
        return MapCodec.of(encoder, decoder, () -> name);
    }

    /** Optional-valued field; present-but-invalid input is a decode error. */
    public static <A> MapCodec<Optional<A>> optionalFieldOpt(String name, Codec<A> codec) {
        MapDecoder<Optional<A>> decoder = new MapDecoder<Optional<A>>() {
            @Override
            public <T> DataResult<Optional<A>> decode(DynamicOps<T> ops, MapLike<T> input) {
                T node = input.get(name);
                if (node == null) {
                    return DataResult.success(Optional.empty());
                }
                return codec.parse(ops, node).map(Optional::of);
            }

            @Override
            public <T> KeyCompressor<T> compressor(DynamicOps<T> ops) {
                return new KeyCompressor<>(ops, keys(ops));
            }

            @Override
            public <T> Stream<T> keys(DynamicOps<T> ops) {
                return Stream.of(ops.createString(name));
            }
        };
        MapEncoder<Optional<A>> encoder = new MapEncoder<Optional<A>>() {
            @Override
            public <T> RecordBuilder<T> encode(Optional<A> input, DynamicOps<T> ops, RecordBuilder<T> prefix) {
                if (input.isEmpty()) {
                    return prefix;
                }
                return prefix.add(name, codec.encodeStart(ops, input.get())
                        .getOrThrow(true, msg -> {
                            throw new IllegalStateException("encode failed for field '" + name + "': " + msg);
                        }));
            }

            @Override
            public <T> KeyCompressor<T> compressor(DynamicOps<T> ops) {
                return new KeyCompressor<>(ops, keys(ops));
            }

            @Override
            public <T> Stream<T> keys(DynamicOps<T> ops) {
                return Stream.of(ops.createString(name));
            }
        };
        return MapCodec.of(encoder, decoder, () -> name);
    }
}
