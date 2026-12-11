package io.github.eykettle.bentosort.client;

import io.github.eykettle.bentosort.config.ConfigStore;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.toasts.SystemToast;
import net.minecraft.network.chat.Component;

/** Reports persistence failures at the command and screen entry points. */
final class ConfigFeedback {

    private static final SystemToast.SystemToastId SAVE_TOAST = new SystemToast.SystemToastId();

    private ConfigFeedback() {
    }

    static Component message(ConfigStore.SessionOnly result) {
        return Component.translatable("bento-sort.notice.config-session-only",
                String.join("; ", result.problems()));
    }

    static int command(FabricClientCommandSource source, ConfigStore.SaveResult result,
            Component changed) {
        if (result instanceof ConfigStore.SessionOnly failure) {
            source.sendError(message(failure));
        } else {
            source.sendFeedback(changed);
        }
        return 1;
    }

    static void screen(ConfigStore.SaveResult result) {
        if (result instanceof ConfigStore.SessionOnly failure) {
            SystemToast.addOrUpdate(Minecraft.getInstance().gui.toastManager(), SAVE_TOAST,
                    Component.translatable("bento-sort.config.title"), message(failure));
        }
    }
}
