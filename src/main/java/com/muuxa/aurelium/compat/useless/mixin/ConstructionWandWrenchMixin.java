package com.muuxa.aurelium.compat.useless.mixin;

import appeng.hooks.WrenchHook;
import appeng.util.InteractionUtil;
import com.muuxa.aurelium.storage.BlockAdvanceIOPort;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(WrenchHook.class)
public abstract class ConstructionWandWrenchMixin {

    @Inject(method = "onPlayerUseBlock", at = @At("HEAD"), cancellable = true)
    private static void aurelium$preservePortFacing(Player player, Level level, InteractionHand hand,
                                                    BlockHitResult hit,
                                                    CallbackInfoReturnable<InteractionResult> cir) {
        if (hand != InteractionHand.MAIN_HAND || player.isSpectator()
                || InteractionUtil.isInAlternateUseMode(player)) {
            return;
        }
        ResourceLocation itemId = BuiltInRegistries.ITEM.getKey(player.getItemInHand(hand).getItem());
        if (!itemId.getNamespace().equals("useless_mod")
                || !(itemId.getPath().equals("endless_beaf_item")
                || itemId.getPath().equals("endless_beaf_wrench"))) {
            return;
        }
        // Let normal block/item use proceed without AE2 consuming it as a rotation.
        if (level.getBlockState(hit.getBlockPos()).getBlock() instanceof BlockAdvanceIOPort) {
            cir.setReturnValue(InteractionResult.PASS);
        }
    }
}
