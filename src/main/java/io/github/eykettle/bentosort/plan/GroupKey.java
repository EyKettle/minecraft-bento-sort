package io.github.eykettle.bentosort.plan;

import io.github.eykettle.bentosort.family.StackKey;
import java.util.Objects;

/** Region ownership, distinct from the text used to order or describe a group. */
public sealed interface GroupKey permits GroupKey.Stack, GroupKey.Shared {
    String orderKey();
    String label();

    static GroupKey stack(StackKey stack) {
        return new Stack(stack);
    }

    static GroupKey shared(String name) {
        return new Shared(name);
    }

    record Stack(StackKey value) implements GroupKey {
        public Stack {
            Objects.requireNonNull(value, "stack");
        }

        @Override
        public String orderKey() {
            return value.item().toString();
        }

        @Override
        public String label() {
            return value.toString();
        }
    }

    record Shared(String name) implements GroupKey {
        public Shared {
            if (name == null || name.isBlank()) {
                throw new IllegalArgumentException("a shared group needs a name");
            }
        }

        @Override
        public String orderKey() {
            return name;
        }

        @Override
        public String label() {
            return name;
        }
    }
}
