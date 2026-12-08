package io.github.eykettle.bentosort.client.mixin;

import io.github.eykettle.bentosort.client.Deposits;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.world.inventory.Slot;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Pseudo
@Mixin(targets = BentoSortMixinPlugin.MOUSE_TWEAKS_MAIN, remap = false)
abstract class MouseTweaksWheelMixin {

    @Inject(method = BentoSortMixinPlugin.FIND_PUSH_SLOTS,
            at = @At("RETURN"), cancellable = true, require = 0)
    private static void bentoSort$choosePushSlots(List<Slot> slots, Slot source, int count,
            boolean mustDistributeAll, CallbackInfoReturnable<List<Slot>> result) {
        if (mustDistributeAll || result.getReturnValue() == null || result.getReturnValue().isEmpty()) {
            return;
        }
        if (!(Minecraft.getInstance().gui.screen() instanceof AbstractContainerScreen<?> screen)
                || slots != screen.getMenu().slots || bentoSort$usesCustomSlotRules(screen)) {
            return;
        }
        Deposits.wheelTargets(screen, source, count).ifPresent(result::setReturnValue);
    }

    // A custom screen owns which slots Mouse Tweaks is allowed to touch, even when
    // it returns the menu's own slot list.
    @Unique
    private static boolean bentoSort$usesCustomSlotRules(AbstractContainerScreen<?> screen) {
        try {
            return Class.forName("yalter.mousetweaks.api.IMTModGuiContainer3Ex", false,
                    screen.getClass().getClassLoader()).isInstance(screen);
        } catch (ClassNotFoundException | LinkageError unavailable) {
            return true;
        }
    }
}
