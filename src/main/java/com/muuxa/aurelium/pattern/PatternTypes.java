package com.muuxa.aurelium.pattern;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.component.DataComponents;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;

/**
 * Registry-id based recognition for pattern items that cannot be decoded through AE2's ordinary
 * {@code PatternDetailsHelper.decodePattern} path.
 */
final class PatternTypes {

    static final String OMNIVERSAL_PATTERN_ID = "useless_mod:omniversal_pattern";
    static final String WILDCARD_PATTERN_ID = "wildcard_pattern:wildcard_pattern";
    static final String OVERLOAD_PATTERN_ID = "ae2lt:overload_pattern";

    private PatternTypes() {
    }

    /** Useless Mod's omniversal pattern; its runtime details live outside AE2's encoded-pattern item. */
    static boolean isOmniversalPattern(ItemStack stack) {
        return is(stack, OMNIVERSAL_PATTERN_ID);
    }

    /** GT wildcard pattern: one item expands to many material-specific processing patterns. */
    static boolean isWildcardPattern(ItemStack stack) {
        return is(stack, WILDCARD_PATTERN_ID);
    }

    /** AE2LT's configured overload pattern; used as a payload fallback if its decoder rejects it. */
    static boolean isOverloadPattern(ItemStack stack) {
        return is(stack, OVERLOAD_PATTERN_ID);
    }

    /** True only for an overload pattern that actually carries its encoded payload. */
    static boolean isConfiguredOverloadPattern(ItemStack stack) {
        if (!isOverloadPattern(stack)) return false;
        CustomData data = stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY);
        return data.copyTag().contains("OverloadPattern");
    }

    private static boolean is(ItemStack stack, String expected) {
        if (stack == null || stack.isEmpty()) return false;
        ResourceLocation id = BuiltInRegistries.ITEM.getKey(stack.getItem());
        return id != null && expected.equals(id.toString());
    }
}
