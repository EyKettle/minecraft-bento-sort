package io.github.eykettle.bentosort.client;

import net.fabricmc.api.ClientModInitializer;

/**
 * Entry point of the client half of Bento Sort.
 *
 * <p>The mod is client-only: it reads a container's slots out of the menu the player already has
 * open and sends ordinary slot clicks back, so a server needs nothing installed for it to work.
 */
public final class BentoSortClient implements ClientModInitializer {
    @Override
    public void onInitializeClient() {
        // Filled in as each piece of the client layer lands.
    }
}
