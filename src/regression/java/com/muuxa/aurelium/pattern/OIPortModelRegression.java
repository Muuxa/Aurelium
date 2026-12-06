package com.muuxa.aurelium.pattern;

import appeng.api.orientation.BlockOrientation;
import appeng.api.orientation.OrientationStrategies;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.Property;

import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;

final class OIPortModelRegression {
    static void run() throws Exception {
        var strategy = OrientationStrategies.full();
        // Build states against an existing owner; the bootstrap registry is already frozen.
        var states = new StateDefinition.Builder<Block, BlockState>(Blocks.STONE)
                .add(strategy.getProperties().toArray(Property<?>[]::new))
                .create(Block::defaultBlockState, BlockState::new);
        for (String suffix : new String[]{"", "_on"}) {
            JsonObject model = json("models/block/advance_io_port" + suffix + ".json");
            JsonObject textures = model.getAsJsonObject("textures");
            JsonObject faces = model.getAsJsonArray("elements").get(0).getAsJsonObject().getAsJsonObject("faces");
            String front = faces.getAsJsonObject("north").get("texture").getAsString().substring(1);
            String expected = "aurelium:block/advance_io_port_top" + (suffix.isEmpty() ? "_off" : "");
            check(textures.get(front).getAsString().equals(expected), "Lettered sprite must be on model north");
            check(!faces.getAsJsonObject("up").get("texture").getAsString().equals("#" + front),
                    "Lettered sprite still duplicated on top");
        }
        JsonObject variants = json("blockstates/advance_io_port.json").getAsJsonObject("variants");
        check(variants.size() == 48, "OI must retain six facings, four spins and two power states");
        for (Direction facing : Direction.values()) {
            for (int spin = 0; spin < 4; spin++) {
                var state = strategy.setOrientation(states.any(), facing, spin);
                check(BlockOrientation.get(strategy, state).rotate(Direction.NORTH) == facing,
                        "Model north is not the placement facing: " + facing + '/' + spin);
                for (boolean powered : new boolean[]{false, true}) {
                    var variant = variants.getAsJsonObject("facing=" + facing.getSerializedName()
                            + ",powered=" + powered + ",spin=" + spin);
                    check(variant != null, "Missing OI orientation variant");
                    check(variant.get("model").getAsString().equals(
                            "aurelium:block/advance_io_port" + (powered ? "_on" : "")),
                            "Power state selects wrong model");
                    // Minecraft's model x/y rotations, followed by AE2's local spin about north.
                    Direction normal = Direction.NORTH;
                    int x = variant.has("x") ? variant.get("x").getAsInt() : 0;
                    int y = variant.has("y") ? variant.get("y").getAsInt() : 0;
                    for (int i = 0; i < x / 90; i++) normal = normal.getClockWise(Direction.Axis.X);
                    for (int i = 0; i < y / 90; i++) normal = normal.getClockWise(Direction.Axis.Y);
                    check(normal == facing, "Blockstate rotates lettering away from facing: " + facing);
                }
            }
        }
        System.out.println("PASS: OI lettering on front in both power states and all 48 facing/spin variants");
    }

    private static JsonObject json(String path) throws Exception {
        try (var stream = OIPortModelRegression.class.getResourceAsStream("/assets/aurelium/" + path)) {
            if (stream == null) throw new AssertionError("Missing resource " + path);
            return JsonParser.parseReader(new InputStreamReader(stream, StandardCharsets.UTF_8)).getAsJsonObject();
        }
    }

    private static void check(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }
}
