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
        mappedEcoBridge();
        foreignEcoBridge();
        verifiedWrites();
        bulkPaste();
        duplicatesAfterSuccessfulWrite();
        rollback();
        mutationThenFailure();
        PatternWorkerRegression.run();
        OIPortModelRegression.run();
        payloadIsolation();
        PatternPayloadRegression.run();
        memoryTransferProbe();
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

    private static final class MappedEcoBus {
        final Inventory inventory = new Inventory(260, (slot, stack) -> true);
        int depth;
        int begins;
        int ends;
        boolean failWrites;

        public InternalInventory getPatternSlotInventory() { return inventory; }
        public void beginPatternBatch() { depth++; begins++; }
        public void endPatternBatch() { depth--; ends++; }
        public void setPatternDirect(int slot, ItemStack stack) {
            if (failWrites) throw new IllegalStateException("Simulated mapped write failure");
            inventory.setItemDirect(slot, stack);
        }
        public void setPatternDirect(Object wrong, ItemStack stack) {
            throw new AssertionError("Wrong ECO bus setter overload");
        }
    }

    private record MappedEcoRef(MappedEcoBus bus, int slot) {
    }

    private static final class MappedEcoHost {
        final MappedEcoBus first = new MappedEcoBus();
        final MappedEcoBus second = new MappedEcoBus();
        List<MappedEcoRef> patternSlotRefs;
        int refreshes;

        public int getPatternInterfaceSlotCount() {
            if (patternSlotRefs == null) {
                List<MappedEcoRef> refs = new ArrayList<>();
                for (MappedEcoBus bus : List.of(first, second)) {
                    for (int i = 0; i < 260; i++) refs.add(new MappedEcoRef(bus, i));
                }
                patternSlotRefs = List.copyOf(refs);
            }
            return patternSlotRefs.size();
        }
        public ItemStack getPatternInterfaceStack(int slot) {
            MappedEcoRef ref = patternSlotRefs.get(slot);
            return ref.bus().inventory.getStackInSlot(ref.slot());
        }
        private void setPatternStack(MappedEcoRef ref, ItemStack stack) {
            ref.bus().setPatternDirect(ref.slot(), stack);
        }
        private void setPatternStack(Object wrong, ItemStack stack) {
            throw new AssertionError("Wrong ECO interface setter overload");
        }
        public void refreshPatternCatalog() { refreshes++; }
    }

    private static InternalInventory mappedEcoInventory(MappedEcoHost host) throws Exception {
        Method factory = PatternContainerAccess.class.getDeclaredMethod("ecoInterfaceInventory", Object.class);
        factory.setAccessible(true);
        InternalInventory inv = (InternalInventory) factory.invoke(null, host);
        check(inv != null && inv.size() == 520, "ECO ref mapping was not resolved");
        return inv;
    }

    private static void mappedEcoBridge() throws Exception {
        MappedEcoHost host = new MappedEcoHost();
        InternalInventory inv = mappedEcoInventory(host);
        List<ItemStack> entries = new ArrayList<>();
        List<Integer> slots = new ArrayList<>();
        Map<ItemStack, AEKey> outputs = new IdentityHashMap<>();
        for (int i = 0; i < 520; i++) {
            ItemStack entry = product(i);
            entries.add(entry);
            slots.add(i);
            outputs.put(entry, primary(entry, 1));
        }
        try (var session = new PatternContainerAccess.PlaceSession(inv, null, entries, slots, null, outputs)) {
            finish(session);
            check(session.placed() == 520 && session.leftover().isEmpty(), "Mapped ECO lost patterns");
            check(host.first.depth == 1 && host.second.depth == 1 && host.refreshes == 0,
                    "Mapped ECO batch was not held until session close");
        }
        check(host.first.depth == 0 && host.second.depth == 0
                        && host.first.begins == 1 && host.second.begins == 1
                        && host.first.ends == 1 && host.second.ends == 1 && host.refreshes == 1,
                "Mapped ECO must close each bus once and refresh the interface once");
        for (int i = 0; i < 520; i++) {
            check(ItemStack.matches(entries.get(i), inv.getStackInSlot(i)), "Mapped payload changed: " + i);
        }
        try (var mutation = PatternContainerAccess.beginMutation(inv)) {
            for (int i = 0; i < 520; i++) {
                check(ItemStack.matches(entries.get(i), mutation.clearSlot(i)), "Mapped cut lost entry: " + i);
            }
        }
        check(host.refreshes == 2 && host.first.depth == 0 && host.second.depth == 0,
                "Mapped cut did not close its batches");
        MappedEcoHost refused = new MappedEcoHost();
        refused.first.failWrites = true;
        try (var session = new PatternContainerAccess.PlaceSession(mappedEcoInventory(refused), null,
                List.of(product(0)), List.of(0), null)) {
            boolean threw = false;
            try { session.step(1, 0); }
            catch (IllegalStateException expected) { threw = true; }
            check(threw && session.placed() == 0 && session.leftover().size() == 1,
                    "Mapped ECO failure consumed a pattern");
        }
        check(refused.first.depth == 0 && refused.second.depth == 0,
                "Mapped ECO error leaked a batch");
        System.out.println("PASS: ECO 21.3 ref setter, 520 distinct outputs, two bus batches, cut and failure cleanup");
    }

    private static void foreignEcoBridge() throws Exception {
        var host = new com.muuxa.aurelium.fixture.ForeignEcoHost();
        host.getPatternInterfaceSlotCount();
        var refsField = host.getClass().getDeclaredField("patternSlotRefs");
        refsField.setAccessible(true);
        Object ref = ((List<?>) refsField.get(host)).getFirst();
        boolean inaccessible = false;
        try { ref.getClass().getMethod("bus").invoke(ref); }
        catch (IllegalAccessException expected) { inaccessible = true; }
        check(inaccessible, "Fixture does not reproduce ECO's cross-package reflection restriction");
        Method factory = PatternContainerAccess.class.getDeclaredMethod("ecoInterfaceInventory", Object.class);
        factory.setAccessible(true);
        InternalInventory inv = (InternalInventory) factory.invoke(null, host);
        check(inv != null && inv.size() == 520,
                "Cross-package non-public ECO record is inaccessible");
        List<ItemStack> entries = new ArrayList<>();
        List<Integer> slots = new ArrayList<>();
        for (int i = 0; i < 520; i++) { entries.add(product(i)); slots.add(i); }
        try (var session = new PatternContainerAccess.PlaceSession(inv, null, entries, slots, null)) {
            finish(session);
            check(session.placed() == 520 && session.leftover().isEmpty(), "Foreign ECO paste failed");
        }
        check(host.refreshes == 1 && host.batchesClosed(1), "Foreign ECO paste leaked batches");
        try (var mutation = PatternContainerAccess.beginMutation(inv)) {
            for (int i = 0; i < 520; i++) {
                check(ItemStack.matches(entries.get(i), mutation.clearSlot(i)), "Foreign ECO cut lost " + i);
            }
        }
        check(host.refreshes == 2 && host.batchesClosed(2), "Foreign ECO cut leaked batches");
        System.out.println("PASS: cross-package private ECO record, 520-slot paste/cut and batch cleanup");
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

    private static void payloadIsolation() throws Exception {
        var registries = net.minecraft.core.RegistryAccess.fromRegistryOfRegistries(
                net.minecraft.core.registries.BuiltInRegistries.REGISTRY);
        List<ItemStack> patterns = new ArrayList<>();
        for (int i = 0; i < 520; i++) patterns.add(product(i));
        ItemStack tool = new ItemStack(Items.STICK);
        var prepared = PatternToolData.prepareAppend(new net.minecraft.nbt.ListTag(), patterns, registries);
        check(prepared.count() == 520 && prepared.compressed() != null, "Cannot prepare 520-stack payload");
        check(PatternToolData.writeCompressed(tool, prepared.count(), prepared.compressed()), "Payload write failed");
        PatternToolData.setOperation(tool, "isolation");
        PatternToolData.setReplaceMode(tool, true);
        CustomData before = tool.get(DataComponents.CUSTOM_DATA);
        var payload = PatternToolData.payload(tool);
        payload.compressed()[0] ^= 1;
        check(before.equals(tool.get(DataComponents.CUSTOM_DATA)), "Payload snapshot aliases the live tool");
        for (int i = 0; i < 1000; i++) {
            check(PatternToolData.countHint(tool) == 520 && PatternToolData.count(tool) == 520
                    && PatternToolData.hasStored(tool) && PatternToolData.isReplaceMode(tool)
                    && "isolation".equals(PatternToolData.operation(tool)) && PatternToolData.invalidCount(tool) == 0
                    && !PatternToolData.isLegacyFormat(tool), "Metadata changed after read");
        }
        check(before == tool.get(DataComponents.CUSTOM_DATA), "Metadata reads rewrote shared CustomData");
        List<ItemStack> decoded = PatternToolData.load(tool, registries);
        check(decoded.size() == 520, "Compressed roundtrip changed count");
        for (int i = 0; i < 520; i++) check(ItemStack.matches(patterns.get(i), decoded.get(i)),
                "Compressed roundtrip changed components: " + i);
        ItemStack other = tool.copy();
        PatternToolData.clearOperation(tool, "isolation");
        check("isolation".equals(PatternToolData.operation(other)), "Metadata write mutated another stack");
        check(PatternToolData.writeCompressed(tool, 0, new byte[0]) && !PatternToolData.hasStored(tool),
                "Empty paste fast path did not clear the payload");
        check(PatternToolData.countHint(other) == 520, "Empty write mutated the copied tool");
        System.out.println("PASS: compressed 520-stack roundtrip, read-only metadata, snapshot isolation and empty writeback");
    }

    /** Only the in-memory transfer core; excludes real pattern decoding, saves, networking and ticks. */
    private static void memoryTransferProbe() {
        for (int count : new int[]{520, 4096, 10000}) {
            List<ItemStack> entries = new ArrayList<>();
            List<Integer> slots = new ArrayList<>();
            Map<ItemStack, AEKey> outputs = new IdentityHashMap<>();
            for (int i = 0; i < count; i++) {
                ItemStack entry = product(i);
                entries.add(entry);
                slots.add(i);
                outputs.put(entry, AEItemKey.of(entry));
            }
            long[] timings = new long[7];
            for (int run = -3; run < timings.length; run++) {
                Inventory inv = new Inventory(count, (slot, stack) -> true);
                long start = System.nanoTime();
                try (var session = new PatternContainerAccess.PlaceSession(inv, null, entries, slots, null, outputs)) {
                    check(session.step(Integer.MAX_VALUE, Long.MAX_VALUE) && session.placed() == count,
                            "Memory paste incomplete");
                }
                try (var mutation = PatternContainerAccess.beginMutation(inv)) {
                    for (int i = 0; i < count; i++) check(mutation.clearSlot(i) != null, "Memory cut failed");
                }
                if (run >= 0) timings[run] = System.nanoTime() - start;
            }
            java.util.Arrays.sort(timings);
            System.out.printf(java.util.Locale.ROOT,
                    "PROBE (not in-game): %,d-slot paste+cut memory core median %.3f ms, 7 runs%n",
                    count, timings[3] / 1_000_000.0);
        }
    }

    private static void check(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }
}
