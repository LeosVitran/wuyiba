package com.wuyiba.data;

import com.mojang.serialization.Codec;
import com.wuyiba.WuYiBaMod;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

public final class ModAttachments {
    public static final DeferredRegister<AttachmentType<?>> ATTACHMENT_TYPES =
            DeferredRegister.create(NeoForgeRegistries.ATTACHMENT_TYPES, WuYiBaMod.MOD_ID);

    /**
     * Permanent shame title persisted across logins and deaths until redeemed.
     */
    public static final DeferredHolder<AttachmentType<?>, AttachmentType<ShameData>> SHAME_DATA =
            ATTACHMENT_TYPES.register("shame_data", () -> AttachmentType.builder(() -> ShameData.NONE)
                    .serialize(ShameData.CODEC)
                    .copyOnDeath()
                    .build());

    /**
     * Game time tick until which a cat ignores new WuYiBa challenges.
     */
    public static final DeferredHolder<AttachmentType<?>, AttachmentType<Long>> CAT_COOLDOWN_UNTIL =
            ATTACHMENT_TYPES.register("cat_cooldown_until", () -> AttachmentType.builder(() -> 0L)
                    .serialize(Codec.LONG)
                    .build());

    /**
     * Marks a cat tamed via WuYiBa duel.
     */
    public static final DeferredHolder<AttachmentType<?>, AttachmentType<Boolean>> LAOWU_CONQUERED =
            ATTACHMENT_TYPES.register("laowu_conquered", () -> AttachmentType.builder(() -> false)
                    .serialize(Codec.BOOL)
                    .build());

    /**
     * Marks whether a wild cat rolled as the legendary Laowu Cat King (0 = unrolled, 1 = normal, 2 = king).
     */
    public static final DeferredHolder<AttachmentType<?>, AttachmentType<Integer>> KING_CAT_STATE =
            ATTACHMENT_TYPES.register("king_cat_state", () -> AttachmentType.builder(() -> 0)
                    .serialize(Codec.INT)
                    .build());

    private ModAttachments() {}
}
