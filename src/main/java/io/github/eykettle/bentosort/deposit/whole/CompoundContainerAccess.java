package io.github.eykettle.bentosort.deposit.whole;

import net.minecraft.world.Container;

/** Only observes the two actual leaves; it exposes no container write. */
public interface CompoundContainerAccess {
    Container bento$first();
    Container bento$second();
}
