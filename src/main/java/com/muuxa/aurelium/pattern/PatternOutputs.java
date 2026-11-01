package com.muuxa.aurelium.pattern;

import appeng.api.crafting.IPatternDetails;
import appeng.api.crafting.PatternDetailsHelper;
import appeng.api.stacks.AEKey;
import appeng.api.stacks.AEItemKey;
import appeng.api.stacks.GenericStack;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

import java.lang.reflect.Method;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/**
 * Primary-output identity of encoded patterns, used to keep a container free of duplicates.
 *
 * <p>Compare the first output's full AE key, including components (NBT), but not its amount.
 * Distinct component-bearing products must remain distinct even when they share an item id.</p>
 */
public final class PatternOutputs {

    private PatternOutputs() {
    }

    /**
     * The primary-output key of an encoded pattern, or {@code null} when the stack is not a
     * decodable pattern (blank patterns, foreign items, malformed data). The GT wildcard pattern
     * deliberately has no single identity: it expands to many material-specific patterns, so it is
     * movable by the tools but excluded from duplicate-by-primary-output matching.
     */
    public static AEKey primaryOutput(ItemStack stack, Level level) {
        if (stack == null || stack.isEmpty() || level == null) return null;
        AEItemKey key = AEItemKey.of(stack);
        return primaryOutput(decode(key, stack, level));
    }

    private static AEKey primaryOutput(IPatternDetails details) {
        if (details == null) return null;
        try {
            GenericStack output = details.getPrimaryOutput();
            return output == null ? null : output.what();
        } catch (Throwable undecodable) {
            return null;
        }
    }

    private static IPatternDetails decode(AEItemKey key, ItemStack stack, Level level) {
        if (stack == null || stack.isEmpty() || level == null) return null;
        try {
            // The key overload avoids rebuilding the AE item key inside every decoder. The stack is
            // retained only for optional pattern families that are identified by their item id.
            IPatternDetails details = PatternDetailsHelper.decodePattern(key, level);
            if (details == null && PatternTypes.isOmniversalPattern(stack)) {
                details = decodeOmniversal(stack, level);
            }
            return details;
        } catch (Throwable undecodable) {
            return null;
        }
    }

    /**
     * Per-operation, in-memory pattern cache. Tool validation, target scanning and replacement all
     * share one instance, so each distinct item + component payload is decoded at most once.
     */
    public static final class Cache {
        private final Map<AEItemKey, IPatternDetails> decoded = new HashMap<>();
        private final Set<AEItemKey> undecodable = new HashSet<>();

        public IPatternDetails details(ItemStack stack, Level level) {
            if (stack == null || stack.isEmpty() || level == null) return null;
            AEItemKey key = AEItemKey.of(stack);
            if (decoded.containsKey(key)) return decoded.get(key);
            if (undecodable.contains(key)) return null;
            IPatternDetails details = decode(key, stack, level);
            if (details == null) {
                undecodable.add(key);
            } else {
                decoded.put(key, details);
            }
            return details;
        }

        public AEKey primaryOutput(ItemStack stack, Level level) {
            return PatternOutputs.primaryOutput(details(stack, level));
        }
    }

    // Useless Mod keeps its omniversal decoder outside AE2's decoder registry. Reflect it once so
    // AURELIUM keeps the optional, compile-time-free dependency style used by the container bridge.
    private static volatile Method omniversalDecode;
    private static volatile boolean omniversalDecodeResolved;

    private static IPatternDetails decodeOmniversal(ItemStack stack, Level level) {
        Method method = omniversalDecode();
        if (method == null) return null;
        try {
            Object decoded = method.invoke(null, AEItemKey.of(stack), level);
            return decoded instanceof IPatternDetails details ? details : null;
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static Method omniversalDecode() {
        if (!omniversalDecodeResolved) {
            synchronized (PatternOutputs.class) {
                if (!omniversalDecodeResolved) {
                    try {
                        Class<?> type = Class.forName(
                                "com.sorrowmist.useless.content.machines.advanced_alloy_furnace.ae.OmniversalPatternDetails");
                        Method method = type.getMethod("decode", AEItemKey.class, Level.class);
                        method.setAccessible(true);
                        omniversalDecode = method;
                    } catch (Throwable notPresent) {
                        omniversalDecode = null;
                    }
                    omniversalDecodeResolved = true;
                }
            }
        }
        return omniversalDecode;
    }

    /** True when both stacks are patterns with the same primary output. */
    public static boolean sameOutput(ItemStack a, ItemStack b, Level level) {
        AEKey keyA = primaryOutput(a, level);
        if (keyA == null) return false;
        AEKey keyB = primaryOutput(b, level);
        return keyA.equals(keyB);
    }
}
