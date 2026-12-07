package com.kuronami.isekaiapi.api.remap;

import com.mojang.serialization.Codec;
import net.minecraft.util.StringRepresentable;
import org.jetbrains.annotations.ApiStatus;

/**
 * Which carving pass a carver belongs to, in the datapack-facing declaration.
 *
 * <p>Minecraft 1.21.1 exposed this as {@code CarvingStep}; 26.x removed the
 * carving-step split from {@code BiomeGenerationSettings} (carvers are one flat list and
 * {@code applyCarvers} runs a single pass), so the 26.2 cell keeps the declaration shape
 * in its own enum. The serialized names stay {@code "air"} / {@code "liquid"} so existing
 * worldshape declarations keep decoding; at runtime both kinds join the one carver list.
 *
 * @since 3.2.0
 */
@ApiStatus.Internal
public enum CarvingStep implements StringRepresentable {
    AIR("air"),
    LIQUID("liquid");

    public static final Codec<CarvingStep> CODEC = StringRepresentable.fromEnum(CarvingStep::values);

    private final String serializedName;

    CarvingStep(String serializedName) {
        this.serializedName = serializedName;
    }

    @Override
    public String getSerializedName() {
        return serializedName;
    }
}
