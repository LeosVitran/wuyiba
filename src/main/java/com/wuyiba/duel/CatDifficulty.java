package com.wuyiba.duel;

import net.minecraft.resources.ResourceKey;
import net.minecraft.world.entity.animal.Cat;
import net.minecraft.world.entity.animal.CatVariant;

public record CatDifficulty(
        String tierName,
        int initialMomentum,
        int drainPerSecond,
        int promptTicks,
        float slamChance,
        float holdChance
) {
    public static final CatDifficulty GENTLE = new CatDifficulty("gentle", 50, 2, 22, 0.14f, 0.24f);
    public static final CatDifficulty STANDARD = new CatDifficulty("standard", 45, 3, 18, 0.26f, 0.30f);
    public static final CatDifficulty FIERCE = new CatDifficulty("fierce", 38, 4, 15, 0.38f, 0.28f);
    public static final CatDifficulty KING = new CatDifficulty("king", 30, 5, 13, 0.44f, 0.30f);

    public static CatDifficulty resolve(Cat cat, boolean isKing) {
        if (isKing) {
            return KING;
        }
        String variantPath = cat.getVariant().unwrapKey()
                .map(ResourceKey::location)
                .map(loc -> loc.getPath())
                .orElse("tabby");

        return switch (variantPath) {
            case "white", "ragdoll", "jellie", "british_shorthair" -> GENTLE;
            case "black", "all_black", "persian", "siamese" -> FIERCE;
            default -> STANDARD; // tabby, red, calico
        };
    }
}
