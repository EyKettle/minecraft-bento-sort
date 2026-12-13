package io.github.eykettle.bentosort.deposit.whole.mixin;

import io.github.eykettle.bentosort.deposit.whole.CompoundContainerAccess;
import net.minecraft.world.CompoundContainer;
import net.minecraft.world.Container;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(CompoundContainer.class)
public interface CompoundContainerAccessor extends CompoundContainerAccess {
    @Override
    @Accessor("container1")
    Container bento$first();

    @Override
    @Accessor("container2")
    Container bento$second();
}
