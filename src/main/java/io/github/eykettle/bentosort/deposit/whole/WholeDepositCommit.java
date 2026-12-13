package io.github.eykettle.bentosort.deposit.whole;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Objects;
import net.minecraft.world.level.block.entity.BlockEntity;

/** Defers only this operation's native publication until its stock is complete. */
final class WholeDepositCommit {
    private static final ThreadLocal<Scope> CURRENT = new ThreadLocal<>();

    private WholeDepositCommit() {
    }

    static void run(List<BlockEntity> owned, Runnable mutation) {
        Objects.requireNonNull(mutation, "mutation");
        if (CURRENT.get() != null) {
            throw new IllegalStateException("Nested whole-deposit stock mutation");
        }
        try (Scope scope = new Scope(owned)) {
            CURRENT.set(scope);
            mutation.run();
        }
    }

    static boolean defer(BlockEntity entity) {
        Scope scope = CURRENT.get();
        if (scope == null || !scope.owned.containsKey(entity)) {
            return false;
        }
        scope.notifications.add(entity);
        return true;
    }

    private static final class Scope implements AutoCloseable {
        private final IdentityHashMap<BlockEntity, Boolean> owned = new IdentityHashMap<>();
        private final List<BlockEntity> notifications = new ArrayList<>();

        private Scope(List<BlockEntity> entities) {
            for (BlockEntity entity : entities) {
                if (!(entity instanceof BlockEntityChangeAccess) || owned.put(entity, true) != null) {
                    throw new IllegalArgumentException("Notification scope needs distinct instrumented entities");
                }
            }
        }

        @Override
        public void close() {
            CURRENT.remove();
            RuntimeException failed = null;
            // Even a partial native write needs every queued original notification attempted.
            for (BlockEntity entity : notifications) {
                try {
                    entity.setChanged();
                } catch (RuntimeException failure) {
                    if (failed == null) {
                        failed = failure;
                    } else if (failed != failure) {
                        failed.addSuppressed(failure);
                    }
                }
            }
            if (failed != null) {
                throw new IllegalStateException("Cannot flush native whole-deposit notifications", failed);
            }
        }
    }
}
