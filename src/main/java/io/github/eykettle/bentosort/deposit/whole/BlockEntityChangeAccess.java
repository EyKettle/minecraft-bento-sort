package io.github.eykettle.bentosort.deposit.whole;

import net.minecraft.world.level.block.entity.BlockEntity;

/** The native publication hook is installed, not a permission to mutate a block entity. */
public interface BlockEntityChangeAccess {
    /** The transformed native class needs a public bridge to the package-owned scope. */
    static boolean defer(BlockEntity entity) {
        return WholeDepositCommit.defer(entity);
    }
}
