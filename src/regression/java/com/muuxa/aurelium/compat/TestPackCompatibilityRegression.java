package com.muuxa.aurelium.compat;

import appeng.api.config.Actionable;
import appeng.api.networking.security.IActionSource;
import appeng.api.stacks.AEKey;
import appeng.api.storage.MEStorage;
import com.muuxa.aurelium.compat.dataenergistics.DEExactBridge;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodInsnNode;

import java.io.IOException;
import java.math.BigInteger;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.zip.ZipFile;

/** Binary-contract checks, not a substitute for an in-game Mixin/inventory integration test. */
public final class TestPackCompatibilityRegression {
    private static final String INVENTORY = "Lappeng/api/inventories/InternalInventory;";
    private static final String STACK = "Lnet/minecraft/world/item/ItemStack;";
    private final List<Path> jars;
    private final Map<String, ClassNode> classes = new HashMap<>();

    private TestPackCompatibilityRegression(Path mods) throws IOException {
        try (var files = Files.list(mods)) {
            jars = files.filter(p -> p.getFileName().toString().endsWith(".jar")).sorted().toList();
        }
        check(!jars.isEmpty(), "No JARs in " + mods);
    }

    public static void main(String[] args) throws Exception {
        var test = new TestPackCompatibilityRegression(Path.of(args[0]));
        test.exactInterfaces();
        test.ecoSlots();
        test.frequencyAndWand();
        test.patternContainers();
        exactTransferBounds();
        System.out.println("Test pack compatibility contracts passed (no game was launched)");
    }

    private ClassNode type(String name) throws IOException {
        if (classes.containsKey(name)) return classes.get(name);
        for (Path jar : jars) {
            try (ZipFile zip = new ZipFile(jar.toFile())) {
                var entry = zip.getEntry(name + ".class");
                if (entry == null) continue;
                ClassNode node = new ClassNode();
                try (var stream = zip.getInputStream(entry)) {
                    new ClassReader(stream).accept(node, 0);
                }
                classes.put(name, node);
                return node;
            }
        }
        throw new AssertionError("Missing target class: " + name);
    }

    private void method(String owner, String name, String descriptor) throws IOException {
        check(type(owner).methods.stream().anyMatch(m -> m.name.equals(name) && m.desc.equals(descriptor)),
                "Missing method: " + owner + '.' + name + descriptor);
    }

    private void exactInterfaces() throws Exception {
        String de = "com/fish_dan_/data_energistics/integration/ae/ae2/grid/";
        ClassNode contract = type(de + "ExactExtractableStorage");
        for (String mixin : List.of("DelegatingMEInventoryDEMixin", "SupplierStorageDEMixin")) {
            Class<?> adapter = Class.forName("com.muuxa.aurelium.compat.dataenergistics.mixin." + mixin);
            for (var required : contract.methods) {
                if ((required.access & Opcodes.ACC_ABSTRACT) == 0) continue;
                boolean implemented = false;
                for (var candidate : adapter.getDeclaredMethods()) {
                    if (candidate.getName().equals(required.name)
                            && org.objectweb.asm.Type.getMethodDescriptor(candidate).equals(required.desc)) {
                        implemented = true;
                    }
                }
                check(implemented, mixin + " does not implement " + required.name + required.desc);
            }
        }
        method(de + "UnlimitedExtractableStorage", "supportsUnlimitedExtraction",
                "(Lappeng/api/stacks/AEKey;Lappeng/api/networking/security/IActionSource;)Z");
        String eco = "cn/dancingsnow/neoecoae/grid/crafting/";
        method(eco + "amount/ExactAmount", "finite", "(Ljava/math/BigInteger;)L" + eco + "amount/ExactAmount;");
        method(eco + "amount/ExactAmount", "unbounded", "()L" + eco + "amount/ExactAmount;");
        method(eco + "display/terminal/ExactAmountSource", "neoecoae$visitExactAmounts",
                "(Ljava/util/function/BiConsumer;)V");
        check(type("appeng/blockentity/grid/AENetworkedBlockEntity").fields.stream()
                .anyMatch(f -> f.name.equals("mainNode") && f.desc.equals("Lappeng/api/networking/IManagedGridNode;")),
                "AE2 main node shadow moved");
        System.out.println("PASS: current DE/ECO exact contracts and concrete Mixin methods");
    }

    private void ecoSlots() throws IOException {
        String base = "cn/dancingsnow/neoecoae/blocks/entity/";
        String host = base + "ECOMachineInterfaceBlockEntity";
        String ref = host + "$PatternSlotRef";
        method(host, "getPatternInterfaceSlotCount", "()I");
        method(host, "getPatternInterfaceStack", "(I)" + STACK);
        method(host, "setPatternStack", "(L" + ref + ";" + STACK + ")V");
        method(ref, "bus", "()L" + base + "crafting/ECOCraftingPatternBusBlockEntity;");
        method(ref, "slot", "()I");
        for (String name : List.of("beginPatternBatch", "endPatternBatch")) {
            method(base + "crafting/ECOCraftingPatternBusBlockEntity", name, "()V");
        }
        method(base + "crafting/ECOCraftingPatternBusBlockEntity", "setPatternDirect", "(I" + STACK + ")V");
        method(base + "crafting/ECOCraftingPatternBusBlockEntity", "getPatternSlotInventory", "()" + INVENTORY);
        check(type(host).fields.stream().anyMatch(f -> f.name.equals("patternSlotRefs")), "ECO refs moved");
        System.out.println("PASS: actual ECO ref setter and public bus batch APIs");
    }

    private void frequencyAndWand() throws IOException {
        String frequency = "com/moakiee/ae2lt/";
        method(frequency + "api/frequency/FrequencyBindingHost", "getFrequencyBindingBlockEntity",
                "()Lappeng/blockentity/grid/AENetworkedBlockEntity;");
        String helper = frequency + "grid/FrequencyBindingHelper";
        method(helper, "<init>", "(L" + frequency + "api/frequency/FrequencyBindingHost;)V");
        for (String name : List.of("serverTick", "onReady", "setRemoved", "clearRemoved", "onChunkUnloaded")) {
            method(helper, name, "()V");
        }
        method(helper, "onMainNodeStateChanged", "(Lappeng/api/networking/IGridNodeListener$State;)V");
        for (String name : List.of("save", "load")) method(helper, name, "(Lnet/minecraft/nbt/CompoundTag;)V");
        String wand = "com/sorrowmist/useless/compat/constructionwand/ConstructionWandLogic";
        method(wand + "$SavedBlock", "restore", "(Lnet/minecraft/server/level/ServerLevel;)V");
        check(type(wand + "$SavedBlock").fields.stream().anyMatch(f -> f.name.equals("beforeState")),
                "Wand saved state shadow moved");
        boolean destroyCall = false;
        for (var m : type(wand).methods) {
            if (!m.name.equals("destroy")) continue;
            for (var insn : m.instructions) {
                if (insn instanceof MethodInsnNode call && call.owner.equals("net/minecraft/server/level/ServerLevel")
                        && call.name.equals("destroyBlock") && call.desc.equals(
                        "(Lnet/minecraft/core/BlockPos;ZLnet/minecraft/world/entity/Entity;)Z")) destroyCall = true;
            }
        }
        check(destroyCall, "Wand WrapOperation target moved");
        method("appeng/hooks/WrenchHook", "onPlayerUseBlock",
                "(Lnet/minecraft/world/entity/player/Player;Lnet/minecraft/world/level/Level;"
                        + "Lnet/minecraft/world/InteractionHand;Lnet/minecraft/world/phys/BlockHitResult;)"
                        + "Lnet/minecraft/world/InteractionResult;");
        System.out.println("PASS: AE2LT frequency lifecycle and Useless wand Mixin target contracts");
    }

    private void patternContainers() throws IOException {
        String de = "com/fish_dan_/data_energistics/common/";
        method(de + "blockentity/trinity/TrinityPatternCoreBlockEntity", "patternInventory", "()" + INVENTORY);
        method(de + "blockentity/trinity/TrinityInformationExchangeDepotBlockEntity", "terminalPartitions",
                "()Lit/unimi/dsi/fastutil/objects/ObjectList;");
        method(de + "blockentity/trinity/TrinityDataCoreBlockEntity", "getPatternCatalog",
                "()L" + de + "trinity/pattern/TrinityPatternCatalog;");
        method(de + "trinity/pattern/TrinityPatternCatalog", "mountedCores",
                "()Lit/unimi/dsi/fastutil/objects/ObjectList;");
        method("com/extendedae_plus/content/matrix/supermatrix/SuperAssemblerMatrixCluster",
                "getPatternInventories", "()[" + INVENTORY);
        String compact = "com/sorrowmist/useless/compat/neoecoae/compact/entity/CompactF9BlockEntity";
        check(type(compact).fields.stream().anyMatch(f -> f.name.equals("exposedBus")), "Compact ECO bus moved");
        check(type("io/github/lounode/ae2cs/common/item/ResonatingPatternItem").superName
                        .equals("appeng/crafting/pattern/EncodedPatternItem"), "Resonating pattern decoder moved");
        System.out.println("PASS: Trinity, super matrix, compact ECO and resonating-pattern entry points");
    }

    private static void exactTransferBounds() {
        class Storage implements MEStorage {
            long requested;
            Actionable mode;
            public long extract(AEKey key, long amount, Actionable action, IActionSource source) {
                requested = amount;
                mode = action;
                return Math.min(amount, 17);
            }
            public long insert(AEKey key, long amount, Actionable action, IActionSource source) {
                requested = amount;
                mode = action;
                return Math.min(amount, 23);
            }
            public net.minecraft.network.chat.Component getDescription() { return null; }
        }
        net.minecraft.SharedConstants.tryDetectVersion();
        net.neoforged.fml.loading.LoadingModList.of(List.of(), List.of(), List.of(), List.of(), Map.of());
        net.minecraft.server.Bootstrap.bootStrap();
        AEKey key = appeng.api.stacks.AEItemKey.of(net.minecraft.world.item.Items.PAPER);
        Storage storage = new Storage();
        BigInteger huge = BigInteger.ONE.shiftLeft(100);
        check(DEExactBridge.extractExact(storage, key, huge, Actionable.SIMULATE, null)
                        .equals(BigInteger.valueOf(17)) && storage.requested == Long.MAX_VALUE
                        && storage.mode == Actionable.SIMULATE,
                "Exact extract overflowed, bypassed wrapper, or returned requested rather than actual count");
        check(DEExactBridge.insertExact(storage, key, huge, Actionable.MODULATE, null)
                        .equals(BigInteger.valueOf(23)) && storage.requested == Long.MAX_VALUE
                        && storage.mode == Actionable.MODULATE,
                "Exact insert overflowed, bypassed wrapper, or lost action mode");
        check(DEExactBridge.extractExact(storage, key, BigInteger.TEN, Actionable.MODULATE, null)
                        .equals(BigInteger.TEN) && storage.requested == 10,
                "Small exact transfer changed");
        storage.requested = -1;
        check(DEExactBridge.insertExact(storage, key, null, Actionable.MODULATE, null).signum() == 0
                        && DEExactBridge.extractExact(storage, key, BigInteger.valueOf(-5),
                        Actionable.MODULATE, null).signum() == 0 && storage.requested == -1,
                "Invalid amount reached inventory");
        System.out.println("PASS: DE 2^100 transfer bounds, actual partial results, action mode and invalid inputs");
    }

    private static void check(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }
}
