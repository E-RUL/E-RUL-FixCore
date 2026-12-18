package com.erul.fixcore.mixin;

import betterquesting.api.questing.IQuest;
import betterquesting.api.utils.BigItemStack;
import com.erul.fixcore.compat.StarterChest;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.entity.player.EntityPlayer;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Pseudo
@Mixin(targets = "bq_standard.rewards.RewardItem", remap = false)
public abstract class MixinBqStarterChest {
    @Shadow @Final public List<BigItemStack> items;

    @Inject(method = "canClaim", at = @At("HEAD"), cancellable = true)
    private void erul$checkStarterChest(EntityPlayer player, Map.Entry<UUID, IQuest> quest,
            CallbackInfoReturnable<Boolean> result) {
        if (quest == null || !StarterChest.QUEST.equals(quest.getKey())) return;
        for (BigItemStack item : items) {
            if (!StarterChest.resolve(item, false)) {
                result.setReturnValue(false);
                return;
            }
        }
    }

    @Redirect(method = "claimReward0", at = @At(value = "INVOKE",
        target = "Lbetterquesting/api/utils/BigItemStack;copy()Lbetterquesting/api/utils/BigItemStack;"))
    private BigItemStack erul$copyStarterChest(BigItemStack template, EntityPlayer player,
            Map.Entry<UUID, IQuest> quest) {
        BigItemStack copy = template.copy();
        if (quest != null && StarterChest.QUEST.equals(quest.getKey()) && !StarterChest.resolve(copy, true)) {
            throw new IllegalStateException("Invalid starter chest slots or unavailable registered items");
        }
        return copy;
    }
}
