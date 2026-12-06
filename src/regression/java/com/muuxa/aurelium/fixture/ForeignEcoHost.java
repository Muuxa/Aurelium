package com.muuxa.aurelium.fixture;

import appeng.api.inventories.InternalInventory;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;

/** Matches ECO's non-public slot-reference type in a different Java package. */
public final class ForeignEcoHost {
    private final Bus first = new Bus();
    private final Bus second = new Bus();
    private List<SlotRef> patternSlotRefs;
    public int refreshes;

    public int getPatternInterfaceSlotCount() {
        if (patternSlotRefs == null) {
            List<SlotRef> refs = new ArrayList<>();
            for (Bus bus : List.of(first, second)) {
                for (int i = 0; i < 260; i++) refs.add(new SlotRef(bus, i));
            }
            patternSlotRefs = List.copyOf(refs);
        }
        return patternSlotRefs.size();
    }

    public ItemStack getPatternInterfaceStack(int slot) {
        throw new AssertionError("Must read the mapped real inventory, not the preview");
    }

    private void setPatternStack(SlotRef ref, ItemStack stack) {
        ref.bus().setPatternDirect(ref.slot(), stack);
    }

    public void refreshPatternCatalog() { refreshes++; }

    public boolean batchesClosed(int count) {
        return first.depth == 0 && second.depth == 0
                && first.begins == count && second.begins == count
                && first.ends == count && second.ends == count;
    }

    private record SlotRef(Bus bus, int slot) { }

    private static final class Bus implements InternalInventory {
        private final ItemStack[] slots = new ItemStack[260];
        private int depth;
        private int begins;
        private int ends;

        Bus() { java.util.Arrays.fill(slots, ItemStack.EMPTY); }
        public InternalInventory getPatternSlotInventory() { return this; }
        public void beginPatternBatch() { depth++; begins++; }
        public void endPatternBatch() { depth--; ends++; }
        public void setPatternDirect(int slot, ItemStack stack) { slots[slot] = stack; }
        public int size() { return slots.length; }
        public ItemStack getStackInSlot(int slot) { return slots[slot]; }
        public void setItemDirect(int slot, ItemStack stack) { slots[slot] = stack; }
    }
}
