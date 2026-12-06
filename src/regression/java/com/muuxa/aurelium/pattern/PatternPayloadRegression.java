package com.muuxa.aurelium.pattern;

import com.muuxa.aurelium.api.AureliumPatternTools;
import com.muuxa.aurelium.storage.KeyCodec;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.IntTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtIo;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;

import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.lang.reflect.InvocationTargetException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Base64;
import java.util.List;
import java.util.zip.GZIPOutputStream;

/** Security budgets and failure atomicity, without starting a game or registering mod items. */
final class PatternPayloadRegression {
    static void run() throws Exception {
        var registries = RegistryAccess.fromRegistryOfRegistries(BuiltInRegistries.REGISTRY);
        for (int count : new int[]{520, 10000}) {
            List<ItemStack> patterns = new ArrayList<>();
            for (int i = 0; i < count; i++) {
                ItemStack pattern = new ItemStack(Items.PAPER);
                CompoundTag data = new CompoundTag();
                data.putInt("variant", i);
                pattern.set(DataComponents.CUSTOM_DATA, CustomData.of(data));
                patterns.add(pattern);
            }
            String encoded = PatternToolData.toBase64Payload(patterns, registries);
            check(encoded != null, "Normal payload rejected: " + count);
            ItemStack tool = new ItemStack(Items.STICK);
            check(PatternToolData.applyBase64Payload(tool, " \n" + encoded + "\r "), "Whitespace compatibility lost");
            List<ItemStack> decoded = PatternToolData.load(tool, registries);
            check(decoded.size() == count, "Roundtrip count changed");
            for (int i = 0; i < count; i++) check(ItemStack.matches(patterns.get(i), decoded.get(i)), "Components lost");
            check(PatternToolData.applyBase64Payload(tool, encoded.replaceAll("=+$", "")), "Unpadded Base64 rejected");
            CompoundTag legacy = new CompoundTag();
            legacy.put("aurelium_patterns", PatternToolData.encode(patterns, registries));
            ItemStack old = new ItemStack(Items.STICK);
            old.set(DataComponents.CUSTOM_DATA, CustomData.of(legacy));
            check(PatternToolData.load(old, registries).size() == count, "Legacy payload no longer readable");
            check(PatternToolData.payloadTag(PatternToolData.toBase64Payload(old)) != null, "Legacy export broken");
            verifyKeyCodec(encoded);
        }
        System.out.println("PASS: 520/10000 component-bearing patterns, legacy exports and both Base64 import paths roundtrip");

        ListTag list = new ListTag();
        list.add(new CompoundTag());
        CompoundTag root = new CompoundTag();
        root.put("l", list);
        byte[] valid = gzip(root);
        ItemStack tool = new ItemStack(Items.STICK);
        check(PatternToolData.applyBase64Payload(tool, b64(valid)), "Fixture rejected");
        PatternToolData.setReplaceMode(tool, true);
        PatternToolData.setOperation(tool, "retain-on-rejection");
        CustomData before = tool.get(DataComponents.CUSTOM_DATA);
        List<String> invalid = new ArrayList<>(Arrays.asList(null, "", " ", "%%%", "AAAA=AAAA", "SGVsbG8=",
                "A".repeat(PatternToolData.MAX_BASE64_CHARS + 1),
                b64(new byte[PatternToolData.MAX_COMPRESSED_BYTES + 1]),
                b64(Arrays.copyOf(valid, valid.length - 4))));
        byte[] badCrc = valid.clone();
        badCrc[badCrc.length - 8] ^= 1;
        invalid.add(b64(badCrc));
        CompoundTag wrong = new CompoundTag();
        ListTag numbers = new ListTag();
        numbers.add(IntTag.valueOf(1));
        wrong.put("l", numbers);
        invalid.add(b64(gzip(wrong)));
        invalid.add(b64(gzip(new CompoundTag())));
        invalid.add(b64(raw(out -> { NbtIo.write(root, out); out.writeByte(1); })));
        invalid.add(b64(raw(out -> {
            out.writeByte(10); out.writeUTF("");
            out.writeByte(7); out.writeUTF("huge");
            out.writeInt((int) PatternToolData.MAX_NBT_BYTES + 1);
        })));
        invalid.add(b64(raw(out -> {
            out.writeByte(10); out.writeUTF("");
            out.writeByte(9); out.writeUTF("l"); out.writeByte(10); out.writeInt(Integer.MAX_VALUE);
        })));
        invalid.add(b64(raw(out -> {
            out.writeByte(10); out.writeUTF("");
            for (int i = 0; i < 513; i++) { out.writeByte(10); out.writeUTF("nested"); }
            for (int i = 0; i < 514; i++) out.writeByte(0);
        })));
        // Compressible data fits the compressed budget but crosses the expanded-stream budget.
        invalid.add(b64(raw(out -> {
            out.writeByte(10); out.writeUTF("");
            out.writeByte(7); out.writeUTF("expanded");
            int size = PatternToolData.MAX_EXPANDED_BYTES + 1;
            out.writeInt(size);
            byte[] zeros = new byte[8192];
            for (int left = size; left > 0; left -= Math.min(left, zeros.length)) {
                out.write(zeros, 0, Math.min(left, zeros.length));
            }
            out.writeByte(0);
        })));
        for (String encoded : invalid) {
            check(PatternToolData.payloadTag(encoded) == null, "Malformed payload accepted");
            check(!PatternToolData.applyBase64Payload(tool, encoded), "Invalid import reported success");
            check(before.equals(tool.get(DataComponents.CUSTOM_DATA)), "Rejected import changed existing data");
            if (encoded != null) {
                try {
                    AureliumPatternTools.item(new Item.Properties(), false).base64Payload(encoded).build();
                    throw new AssertionError("Java API silently created an empty tool");
                } catch (IllegalArgumentException expected) { }
                check(!KeyCodec.isValidToken(token(encoded)), "KeyCodec syntax path bypassed payload validation");
                check(KeyCodec.decode(token(encoded), registries) == null, "KeyCodec did not reject malformed tool");
            }
        }
        try {
            PatternToolData.readPayload(new PatternToolData.Payload(new byte[]{1, 2, 3}, null));
            throw new AssertionError("Unreadable stash became an empty list");
        } catch (IllegalArgumentException expected) { }
        CompoundTag corrupt = new CompoundTag();
        corrupt.putByteArray("aurelium_patterns_gz", new byte[]{1, 2, 3});
        tool.set(DataComponents.CUSTOM_DATA, CustomData.of(corrupt));
        before = tool.get(DataComponents.CUSTOM_DATA);
        check(PatternToolData.appendToStored(tool, List.of(new ItemStack(Items.PAPER)), registries) == -1,
                "Append overwrote unreadable stash");
        check(before.equals(tool.get(DataComponents.CUSTOM_DATA)), "Failed append mutated data");
        System.out.println("PASS: Base64/size/gzip CRC/truncation/NBT type/depth/allocation/expansion rejection; originals retained");
    }

    private static void verifyKeyCodec(String encoded) throws Exception {
        var method = KeyCodec.class.getDeclaredMethod("unpackToolPayload", CompoundTag.class);
        method.setAccessible(true);
        CompoundTag root = toolTag(encoded);
        method.invoke(null, root);
        CompoundTag holder = root.getCompound("components").getCompound("minecraft:custom_data");
        check(Arrays.equals(holder.getByteArray("aurelium_patterns_gz"), Base64.getDecoder().decode(encoded)),
                "KeyCodec changed gzip bytes");
        check(holder.getInt("aurelium_patterns_n") > 0 && !holder.contains("aurelium_patterns_gz_b64"),
                "KeyCodec failed to restore actual count");
        CompoundTag invalid = toolTag("%%%");
        CompoundTag before = invalid.copy();
        try {
            method.invoke(null, invalid);
            throw new AssertionError("KeyCodec silently cleared invalid payload");
        } catch (InvocationTargetException expected) {
            check(expected.getCause() instanceof IllegalArgumentException, "Unexpected KeyCodec exception");
        }
        check(invalid.equals(before), "KeyCodec discarded invalid payload instead of rejecting");
    }

    private static CompoundTag toolTag(String encoded) {
        CompoundTag holder = new CompoundTag();
        holder.putString("aurelium_patterns_gz_b64", encoded);
        holder.putInt("aurelium_patterns_n", 999999);
        CompoundTag components = new CompoundTag();
        components.put("minecraft:custom_data", holder);
        CompoundTag tool = new CompoundTag();
        tool.putString("id", "aurelium:pattern_cut_tool");
        tool.put("components", components);
        return tool;
    }

    private static String token(String encoded) { return "key:" + toolTag(encoded); }
    private static String b64(byte[] bytes) { return Base64.getEncoder().encodeToString(bytes); }
    private static byte[] gzip(CompoundTag root) throws Exception { return raw(out -> NbtIo.write(root, out)); }
    private interface Writer { void write(DataOutputStream out) throws Exception; }
    private static byte[] raw(Writer writer) throws Exception {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (DataOutputStream out = new DataOutputStream(new GZIPOutputStream(bytes))) { writer.write(out); }
        return bytes.toByteArray();
    }
    private static void check(boolean value, String message) { if (!value) throw new AssertionError(message); }
}
