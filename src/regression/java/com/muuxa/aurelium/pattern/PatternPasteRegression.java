package com.muuxa.aurelium.pattern;

import appeng.api.crafting.IPatternDetails;
import appeng.api.inventories.InternalInventory;
import appeng.api.stacks.AEItemKey;
import appeng.api.stacks.AEKey;
import appeng.api.stacks.GenericStack;
import net.minecraft.SharedConstants;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;

import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.IdentityHashMap;
import java.util.Set;

/** Component-sensitive paste regressions, run by Gradle's patternRegression task. */
public final class PatternPasteRegression {
    public static void main(String[] args) throws Exception {
        SharedConstants.tryDetectVersion();
        net.neoforged.fml.loading.LoadingModList.of(List.of(), List.of(), List.of(), List.of(), java.util.Map.of());
        Bootstrap.bootStrap();
        distinctComponents();
        refusedHead();
        slotSpecificFilters();
        allRefused();
        exactOverload();
        ecoBridge();
        verifiedWrites();
        bulkPaste();
        duplicatesAfterSuccessfulWrite();
        rollback();
        mutationThenFailure();
        System.out.println("Pattern paste regression tests passed");
    }

    private static ItemStack product(int variant) {
        ItemStack stack = new ItemStack(Items.PAPER);
        CompoundTag tag = new CompoundTag();
        tag.putInt("variant", variant);
        stack.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
        return stack;
    }

    private static AEKey primary(ItemStack output, long amount) throws Exception {
        IPatternDetails details = (IPatternDetails) Proxy.newProxyInstance(
                IPatternDetails.class.getClassLoader(), new Class<?>[]{IPatternDetails.class},
                (proxy, method, args) -> {
                    if (method.getName().equals("getPrimaryOutput")) {
                        return new GenericStack(AEItemKey.of(output), amount);
                    }
                    throw new UnsupportedOperationException(method.getName());
                });
        Method method = PatternOutputs.class.getDeclaredMethod("primaryOutput", IPatternDetails.class);
        method.setAccessible(true);
        return (AEKey) method.invoke(null, details);
    }

    private static void distinctComponents() throws Exception {
        Set<AEKey> outputs = new HashSet<>();
        for (int i = 0; i < 520; i++) outputs.add(primary(product(i), 1));
        check(outputs.size() == 520, "Distinct NBT products collapsed: " + outputs.size());
        check(primary(product(0), 1).equals(primary(product(0), 64)), "Output amounts must not affect duplication");
        System.out.println("PASS: 520 NBT variants remain distinct; identical output with different amount is duplicate");
    }

    private static void refusedHead() {
        ItemStack blocked = product(0);
        ItemStack accepted = product(1);
        InternalInventory inv = new InternalInventory() {
            final ItemStack[] slots = { ItemStack.EMPTY, ItemStack.EMPTY };
            public int size() { return slots.length; }
            public ItemStack getStackInSlot(int slot) { return slots[slot]; }
            public void setItemDirect(int slot, ItemStack stack) {
                if (!ItemStack.isSameItemSameComponents(stack, blocked)) slots[slot] = stack;
            }
        };
        try (var session = new PatternContainerAccess.PlaceSession(inv, null,
                new ArrayList<>(List.of(blocked, accepted)), List.of(0, 1), null)) {
            finish(session);
            check(session.placed() == 1, "Refused head blocked accepted follower, placed=" + session.placed());
            check(session.leftover().size() == 1 && session.leftover().getFirst() == blocked,
                    "Refused item must remain in the tool");
        }
        System.out.println("PASS: refused head does not block later entries");
    }

    private static final class Inventory implements InternalInventory {
        private final ItemStack[] slots;
        private final java.util.function.BiPredicate<Integer, ItemStack> filter;

        Inventory(int size, java.util.function.BiPredicate<Integer, ItemStack> filter) {
            slots = new ItemStack[size];
            java.util.Arrays.fill(slots, ItemStack.EMPTY);
            this.filter = filter;
        }

        public int size() { return slots.length; }
        public ItemStack getStackInSlot(int slot) { return slots[slot]; }
        public void setItemDirect(int slot, ItemStack stack) { slots[slot] = stack; }
        public boolean isItemValid(int slot, ItemStack stack) { return filter.test(slot, stack); }
    }

    private static void finish(PatternContainerAccess.PlaceSession session) {
        for (int tick = 0; tick < 10_000; tick++) {
            if (session.step(1, 0)) return;
        }
        throw new AssertionError("Placement did not terminate within bounded slices");
    }

    private static void slotSpecificFilters() {
        ItemStack a = product(0), b = product(1);
        Inventory inv = new Inventory(2, (slot, stack) -> slot == (stack == a ? 1 : 0));
        try (var session = new PatternContainerAccess.PlaceSession(inv, null, List.of(a, b), List.of(0, 1), null)) {
            finish(session);
            check(session.placed() == 2 && session.leftover().isEmpty(), "Slot-specific filters wasted usable slots");
            check(ItemStack.matches(b, inv.getStackInSlot(0)) && ItemStack.matches(a, inv.getStackInSlot(1)),
                    "Patterns landed in incompatible slots");
            check(session.filterRefused() == 0, "Successful retries reported as refused");
        }
        System.out.println("PASS: per-slot filters preserve usable slots across tick slices");
    }

    private static void allRefused() {
        List<ItemStack> entries = List.of(product(0), product(1), product(2));
        Inventory inv = new Inventory(3, (slot, stack) -> false);
        try (var session = new PatternContainerAccess.PlaceSession(inv, null, entries, List.of(0, 1, 2), null)) {
            finish(session);
            check(session.placed() == 0 && session.leftover().size() == 3, "Refused entries were lost");
            check(session.filterRefused() == 3, "Refusal count must count entries, not attempts");
            check(session.leftover().containsAll(entries), "Refused payload references changed");
        }
        System.out.println("PASS: all-refused paste terminates and preserves all entries");
    }

    private static class EcoOverloads {
        int writes;
        private void setPatternStack(Object ref, ItemStack stack) {
            throw new AssertionError("Selected the reference overload for an integer slot");
        }
        private void setPatternStack(int slot, ItemStack stack) { writes++; }
    }

    private static final class DerivedEco extends EcoOverloads {}

    private static void exactOverload() throws Exception {
        Method resolver = PatternContainerAccess.class.getDeclaredMethod(
                "declaredMethod", Class.class, String.class, Class[].class);
        resolver.setAccessible(true);
        Method setter = (Method) resolver.invoke(null, DerivedEco.class, "setPatternStack",
                new Class<?>[]{int.class, ItemStack.class});
        EcoOverloads host = new DerivedEco();
        setter.invoke(host, 0, product(0));
        check(host.writes == 1 && setter.getParameterTypes()[0] == int.class, "Wrong ECO setter overload");
        System.out.println("PASS: ECO integer setter selected exactly, including inherited private overloads");
    }

    private static void verifiedWrites() {
        ItemStack wanted = product(0), wrong = product(1);
        InternalInventory inv = new InternalInventory() {
            ItemStack stored = ItemStack.EMPTY;
            public int size() { return 1; }
            public ItemStack getStackInSlot(int slot) { return stored; }
            public void setItemDirect(int slot, ItemStack stack) { stored = wrong.copy(); }
        };
        try (var session = new PatternContainerAccess.PlaceSession(inv, null, List.of(wanted), List.of(0), null)) {
            finish(session);
            check(session.placed() == 0 && session.leftover().getFirst() == wanted,
                    "A nonempty but different payload was counted as success");
        }
        System.out.println("PASS: wrong component payload does not consume a tool entry");
    }

    private static final class EcoBridgeHost {
        final ItemStack[] slots = new ItemStack[520];
        int refreshes;
        boolean failWrites;

        EcoBridgeHost() { java.util.Arrays.fill(slots, ItemStack.EMPTY); }
        public ItemStack getPatternInterfaceStack(int slot) { return slots[slot]; }
        public void refreshPatternCatalog() { refreshes++; }
        private void setPatternStack(int slot, ItemStack stack) {
            if (failWrites) throw new IllegalStateException("Simulated ECO bridge failure");
            slots[slot] = stack;
        }
        private void setPatternStack(Object ref, ItemStack stack) {
            throw new AssertionError("Wrong ECO overload");
        }
    }

    private static InternalInventory ecoInventory(EcoBridgeHost host) throws Exception {
        Method get = EcoBridgeHost.class.getMethod("getPatternInterfaceStack", int.class);
        Method refresh = EcoBridgeHost.class.getMethod("refreshPatternCatalog");
        Method resolver = PatternContainerAccess.class.getDeclaredMethod(
                "declaredMethod", Class.class, String.class, Class[].class);
        resolver.setAccessible(true);
        Method set = (Method) resolver.invoke(null, EcoBridgeHost.class, "setPatternStack",
                new Class<?>[]{int.class, ItemStack.class});
        Class<?> adapter = Class.forName("com.muuxa.aurelium.pattern.PatternContainerAccess$EcoInterfaceInventory");
        var constructor = adapter.getDeclaredConstructor(Object.class, int.class, Method.class,
                Method.class, Method.class, java.lang.reflect.Field.class);
        constructor.setAccessible(true);
        get.setAccessible(true);
        refresh.setAccessible(true);
        return (InternalInventory) constructor.newInstance(host, host.slots.length, get, set, refresh, null);
    }

    private static void ecoBridge() throws Exception {
        EcoBridgeHost host = new EcoBridgeHost();
        InternalInventory inv = ecoInventory(host);
        List<ItemStack> entries = new ArrayList<>();
        List<Integer> slots = new ArrayList<>();
        for (int i = 0; i < 520; i++) {
            entries.add(product(i));
            slots.add(i);
        }
        try (var session = new PatternContainerAccess.PlaceSession(inv, null, entries, slots, null)) {
            finish(session);
            check(session.placed() == 520 && session.leftover().isEmpty(), "ECO bridge lost writes");
            check(host.refreshes == 0, "ECO interface refreshed before bulk close");
        }
        check(host.refreshes == 1, "ECO interface did not refresh exactly once after the batch");
        for (int i = 0; i < 520; i++) check(ItemStack.matches(entries.get(i), host.slots[i]),
                "ECO bridge altered payload at slot " + i);
        EcoBridgeHost failed = new EcoBridgeHost();
        failed.failWrites = true;
        try (var session = new PatternContainerAccess.PlaceSession(ecoInventory(failed), null,
                List.of(product(0)), List.of(0), null)) {
            boolean reported = false;
            try { session.step(1, 0); }
            catch (IllegalStateException expected) { reported = true; }
            check(reported && session.placed() == 0 && session.leftover().size() == 1,
                    "ECO invocation failure was swallowed or consumed a pattern");
        }
        System.out.println("PASS: actual ECO adapter handles 520 writes, one refresh, and explicit write failures");
    }

    private static void bulkPaste() throws Exception {
        List<ItemStack> entries = new ArrayList<>();
        List<Integer> slots = new ArrayList<>();
        Map<ItemStack, AEKey> outputs = new IdentityHashMap<>();
        for (int i = 0; i < 520; i++) {
            ItemStack entry = product(i);
            entries.add(entry);
            slots.add(i);
            outputs.put(entry, primary(entry, 1));
        }
        Inventory inv = new Inventory(520, (slot, stack) -> true);
        try (var session = new PatternContainerAccess.PlaceSession(inv, null, entries, slots, null, outputs)) {
            finish(session);
            check(session.placed() == 520 && session.leftover().isEmpty() && session.duplicateRefused() == 0,
                    "520-entry component-sensitive paste failed");
            for (int i = 0; i < 520; i++) check(ItemStack.matches(entries.get(i), inv.getStackInSlot(i)),
                    "Payload changed at slot " + i);
        }
        System.out.println("PASS: 520 NBT-distinct entries paste without false duplicates or payload changes");
    }

    private static void duplicatesAfterSuccessfulWrite() throws Exception {
        ItemStack rejected = product(0), accepted = product(1), duplicate = product(2);
        AEKey sameOutput = primary(product(10), 1);
        Map<ItemStack, AEKey> outputs = new IdentityHashMap<>();
        outputs.put(rejected, sameOutput);
        outputs.put(accepted, sameOutput);
        outputs.put(duplicate, sameOutput);
        Inventory inv = new Inventory(1, (slot, stack) -> stack != rejected);
        try (var session = new PatternContainerAccess.PlaceSession(inv, null,
                List.of(rejected, accepted, duplicate), List.of(0), null, outputs)) {
            finish(session);
            check(session.placed() == 1 && ItemStack.matches(accepted, inv.getStackInSlot(0)),
                    "A refused pattern reserved its output before a successful write");
            check(session.duplicateRefused() == 2 && session.leftover().containsAll(List.of(rejected, duplicate)),
                    "Duplicate entries after the last free slot were lost or misclassified");
            check(session.filterRefused() == 0, "A final duplicate was also counted as refused");
        }
        System.out.println("PASS: only verified writes reserve outputs; duplicates remain in tool even at capacity");
    }

    private static void rollback() {
        ItemStack a = product(0), b = product(1), external = product(2);
        Inventory inv = new Inventory(2, (slot, stack) -> true);
        try (var session = new PatternContainerAccess.PlaceSession(inv, null, List.of(a, b), List.of(0, 1), null)) {
            finish(session);
            inv.setItemDirect(1, external);
            check(session.rollback() == 1, "Rollback removed an unrelated replacement");
            check(inv.getStackInSlot(0).isEmpty() && inv.getStackInSlot(1) == external,
                    "Rollback must preserve changes made by someone else");
        }
        System.out.println("PASS: rollback removes only verified unchanged placements");
    }

    private static void mutationThenFailure() {
        ItemStack pattern = product(0);
        InternalInventory inv = new InternalInventory() {
            ItemStack stored = ItemStack.EMPTY;
            boolean failNext = true;
            public int size() { return 1; }
            public ItemStack getStackInSlot(int slot) { return stored; }
            public void setItemDirect(int slot, ItemStack stack) {
                stored = stack;
                if (failNext) {
                    failNext = false;
                    throw new IllegalStateException("Notification failed after storing");
                }
            }
        };
        try (var session = new PatternContainerAccess.PlaceSession(inv, null, List.of(pattern), List.of(0), null)) {
            boolean threw = false;
            try { session.step(1, 0); }
            catch (IllegalStateException expected) { threw = true; }
            check(threw && ItemStack.matches(pattern, inv.getStackInSlot(0)), "Failure fixture did not write first");
            check(session.rollback() == 1 && inv.getStackInSlot(0).isEmpty()
                    && session.leftover().getFirst() == pattern, "Write-before-error was not rolled back");
        }
        InternalInventory clearing = new InternalInventory() {
            ItemStack stored = pattern.copy();
            public int size() { return 1; }
            public ItemStack getStackInSlot(int slot) { return stored; }
            public void setItemDirect(int slot, ItemStack stack) {
                stored = stack;
                throw new IllegalStateException("Notification failed after clearing");
            }
        };
        try (var mutation = PatternContainerAccess.beginMutation(clearing)) {
            check(ItemStack.matches(pattern, mutation.clearSlot(0)) && clearing.getStackInSlot(0).isEmpty(),
                    "Cleared pattern was lost after a notification failure");
        }
        System.out.println("PASS: mutations followed by callback failures preserve rollback/replacement records");
    }

    private static void check(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }
}
