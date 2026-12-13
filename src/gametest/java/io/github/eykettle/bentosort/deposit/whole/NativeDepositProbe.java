package io.github.eykettle.bentosort.deposit.whole;

import java.util.Objects;
import java.util.function.Consumer;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.level.block.entity.BlockEntity;

/** Test-only observation of actual native calls, with no replacement setter or publication. */
public final class NativeDepositProbe {
    private static final ThreadLocal<Scope> CURRENT = new ThreadLocal<>();

    private NativeDepositProbe() {
    }

    public static Scope observe(Consumer<Slot> writes, Consumer<BlockEntity> publications) {
        if (CURRENT.get() != null) {
            throw new IllegalStateException("Nested native deposit observation");
        }
        Scope scope = new Scope(writes, publications);
        CURRENT.set(scope);
        return scope;
    }

    public static void write(Slot slot) {
        Scope scope = CURRENT.get();
        if (scope != null) {
            scope.writes.accept(slot);
        }
    }

    public static void publish(BlockEntity entity) {
        Scope scope = CURRENT.get();
        if (scope != null) {
            scope.publications.accept(entity);
        }
    }

    public static final class Scope implements AutoCloseable {
        private final Consumer<Slot> writes;
        private final Consumer<BlockEntity> publications;

        private Scope(Consumer<Slot> writes, Consumer<BlockEntity> publications) {
            this.writes = Objects.requireNonNull(writes, "writes");
            this.publications = Objects.requireNonNull(publications, "publications");
        }

        @Override
        public void close() {
            CURRENT.remove();
        }
    }
}
