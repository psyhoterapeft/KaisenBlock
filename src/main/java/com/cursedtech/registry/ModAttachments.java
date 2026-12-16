package com.cursedtech.registry;

import com.cursedtech.CursedTech;
import com.mojang.serialization.Codec;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;

@SuppressWarnings("UnstableApiUsage")
public final class ModAttachments {
    public static final AttachmentType<String> CHARACTER = AttachmentRegistry.<String>builder()
        .persistent(Codec.STRING)
        .copyOnDeath()
        .buildAndRegister(CursedTech.id("character"));

    public static final AttachmentType<Integer> SHADOW_MASTERY = AttachmentRegistry.<Integer>builder()
        .persistent(Codec.intRange(0, com.cursedtech.ability.ShadowKind.MASK)).copyOnDeath()
        .buildAndRegister(CursedTech.id("shadow_mastery"));
    public static final AttachmentType<Integer> SHADOW_SELECTION = AttachmentRegistry.<Integer>builder()
        .persistent(Codec.intRange(0, com.cursedtech.ability.ShadowKind.COUNT - 1)).copyOnDeath()
        .buildAndRegister(CursedTech.id("shadow_selection"));
    public static final AttachmentType<Long> SHADOW_READY_AT = AttachmentRegistry.<Long>builder()
        .persistent(Codec.LONG).copyOnDeath()
        .buildAndRegister(CursedTech.id("shadow_ready_at"));

    private ModAttachments() {}

    public static void init() {}
}
