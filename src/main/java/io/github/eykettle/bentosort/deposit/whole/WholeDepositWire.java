package io.github.eykettle.bentosort.deposit.whole;

import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import io.netty.handler.codec.DecoderException;
import io.netty.handler.codec.EncoderException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.codec.StreamDecoder;
import net.minecraft.network.codec.StreamEncoder;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/** A bounded read set and references to cargo, never arbitrary destination stacks. */
public final class WholeDepositWire {
    static final int VERSION = 1;
    static final int BODY_BUDGET = 1_048_576;
    static final int MAX_CELLS = 54;
    static final int MAX_COUNT = 99;

    private static final StreamCodec<RegistryFriendlyByteBuf, ItemStack> STACK_CODEC =
            ItemStack.validatedStreamCodec(ItemStack.OPTIONAL_UNTRUSTED_STREAM_CODEC);

    private WholeDepositWire() {
    }

    public record Hello(int containerId, long ticket) implements CustomPacketPayload {
        public static final Type<Hello> TYPE = typeOf("whole_deposit_hello_v1");
        public static final StreamCodec<RegistryFriendlyByteBuf, Hello> CODEC = framed(
                (out, value) -> {
                    out.writeVarInt(value.containerId);
                    out.writeVarLong(value.ticket);
                },
                in -> new Hello(nonnegative(in.readVarInt(), "containerId"),
                        positive(in.readVarLong(), "ticket")));

        public Hello {
            nonnegative(containerId, "containerId");
            positive(ticket, "ticket");
        }

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    public record Offer(int containerId, long ticket, long epoch, List<Integer> slots)
            implements CustomPacketPayload {
        public static final Type<Offer> TYPE = typeOf("whole_deposit_offer_v1");
        public static final StreamCodec<RegistryFriendlyByteBuf, Offer> CODEC = framed(
                (out, value) -> {
                    out.writeVarInt(value.containerId);
                    out.writeVarLong(value.ticket);
                    out.writeVarLong(value.epoch);
                    out.writeVarInt(value.slots.size());
                    for (int slot : value.slots) {
                        out.writeVarInt(slot);
                    }
                },
                in -> {
                    int containerId = nonnegative(in.readVarInt(), "containerId");
                    long ticket = positive(in.readVarLong(), "ticket");
                    long epoch = in.readVarLong();
                    int size = bounded(in.readVarInt(), MAX_CELLS, "scope size");
                    List<Integer> slots = new ArrayList<>(size);
                    for (int cell = 0; cell < size; cell++) {
                        slots.add(nonnegative(in.readVarInt(), "scope slot"));
                    }
                    return new Offer(containerId, ticket, epoch, slots);
                });

        public Offer {
            nonnegative(containerId, "containerId");
            positive(ticket, "ticket");
            if (epoch == 0) {
                require(slots.isEmpty(), "an unsupported offer has no scope");
            } else {
                positive(epoch, "epoch");
                scopeSize(slots.size());
            }
            slots = List.copyOf(slots);
            for (int slot : slots) {
                nonnegative(slot, "scope slot");
            }
            require(new HashSet<>(slots).size() == slots.size(), "scope slots must be unique");
        }

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    public record Target(int reference, int count) {
        public Target {
            require(reference >= -1 && reference <= MAX_CELLS, "target reference is out of range");
            bounded(count, MAX_COUNT, "target count");
            require((reference == -1) == (count == 0), "empty target is (-1, 0)");
        }
    }

    public record Stock(List<ItemStack> cells, ItemStack source, ItemStack carried) {
        public Stock {
            scopeSize(cells.size());
            cells = copied(cells);
            source = copied(source);
            carried = copied(carried);
        }

        @Override
        public List<ItemStack> cells() {
            return copied(cells);
        }

        @Override
        public ItemStack source() {
            return source.copy();
        }

        @Override
        public ItemStack carried() {
            return carried.copy();
        }
    }

    public record Request(int containerId, long epoch, long sequence, int sourceSlot,
            Stock before, List<Target> target, long frozenMask) implements CustomPacketPayload {
        public static final Type<Request> TYPE = typeOf("whole_deposit_request_v1");
        public static final StreamCodec<RegistryFriendlyByteBuf, Request> CODEC = framed(
                (out, value) -> {
                    out.writeVarInt(value.containerId);
                    out.writeVarLong(value.epoch);
                    out.writeVarLong(value.sequence);
                    out.writeVarInt(value.sourceSlot);
                    writeStock(out, value.before);
                    out.writeVarInt(value.target.size());
                    for (Target cell : value.target) {
                        out.writeVarInt(cell.reference + 1);
                        out.writeVarInt(cell.count);
                    }
                    out.writeLong(value.frozenMask);
                },
                in -> {
                    int containerId = nonnegative(in.readVarInt(), "containerId");
                    long epoch = positive(in.readVarLong(), "epoch");
                    long sequence = positive(in.readVarLong(), "sequence");
                    int sourceSlot = nonnegative(in.readVarInt(), "sourceSlot");
                    Stock before = readStock(in);
                    int size = bounded(in.readVarInt(), MAX_CELLS, "target size");
                    require(size == before.cells.size(), "target must cover the full scope");
                    List<Target> target = new ArrayList<>(size);
                    for (int cell = 0; cell < size; cell++) {
                        int reference = bounded(in.readVarInt(), size + 1, "target reference") - 1;
                        int count = bounded(in.readVarInt(), MAX_COUNT, "target count");
                        target.add(new Target(reference, count));
                    }
                    return new Request(containerId, epoch, sequence, sourceSlot,
                            before, target, in.readLong());
                });

        public Request {
            nonnegative(containerId, "containerId");
            positive(epoch, "epoch");
            positive(sequence, "sequence");
            nonnegative(sourceSlot, "sourceSlot");
            Objects.requireNonNull(before, "before");
            int size = before.cells.size();
            require(target.size() == size, "target must cover the full scope");
            require((frozenMask >>> size) == 0, "frozen mask exceeds the scope");
            target = List.copyOf(target);
            for (Target cell : target) {
                require(cell.reference <= size, "target reference exceeds the stock");
                if (cell.reference >= 0) {
                    ItemStack referenced = cell.reference == size
                            ? before.source : before.cells.get(cell.reference);
                    require(!referenced.isEmpty(), "nonempty target needs nonempty stock");
                }
            }
        }

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    public record Reply(int containerId, long epoch, long sequence, int sourceSlot,
            Status status, Optional<Stock> after) implements CustomPacketPayload {
        public static final Type<Reply> TYPE = typeOf("whole_deposit_reply_v1");
        public static final StreamCodec<RegistryFriendlyByteBuf, Reply> CODEC = framed(
                (out, value) -> {
                    out.writeVarInt(value.containerId);
                    out.writeVarLong(value.epoch);
                    out.writeVarLong(value.sequence);
                    out.writeVarInt(value.sourceSlot);
                    out.writeVarInt(value.status.ordinal());
                    out.writeBoolean(value.after.isPresent());
                    value.after.ifPresent(stock -> writeStock(out, stock));
                },
                in -> {
                    int containerId = nonnegative(in.readVarInt(), "containerId");
                    long epoch = positive(in.readVarLong(), "epoch");
                    long sequence = positive(in.readVarLong(), "sequence");
                    int sourceSlot = nonnegative(in.readVarInt(), "sourceSlot");
                    int status = bounded(in.readVarInt(), Status.values().length - 1, "status");
                    int present = bounded(in.readUnsignedByte(), 1, "after flag");
                    Optional<Stock> after = present == 1 ? Optional.of(readStock(in)) : Optional.empty();
                    return new Reply(containerId, epoch, sequence, sourceSlot,
                            Status.values()[status], after);
                });

        public Reply {
            nonnegative(containerId, "containerId");
            positive(epoch, "epoch");
            positive(sequence, "sequence");
            nonnegative(sourceSlot, "sourceSlot");
            Objects.requireNonNull(status, "status");
            Objects.requireNonNull(after, "after");
            require(status != Status.APPLIED || after.isPresent(), "applied reply needs final stock");
        }

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    public enum Status {
        APPLIED, STALE_SESSION, STALE_STOCK, INVALID_PLAN,
        UNSUPPORTED, DUPLICATE, OUT_OF_ORDER, UNKNOWN
    }

    static boolean same(Stock left, Stock right) {
        if (left.cells.size() != right.cells.size()
                || !ItemStack.matches(left.source, right.source)
                || !ItemStack.matches(left.carried, right.carried)) {
            return false;
        }
        for (int cell = 0; cell < left.cells.size(); cell++) {
            if (!ItemStack.matches(left.cells.get(cell), right.cells.get(cell))) {
                return false;
            }
        }
        return true;
    }

    private static <T extends CustomPacketPayload> CustomPacketPayload.Type<T> typeOf(String name) {
        return new CustomPacketPayload.Type<>(Identifier.fromNamespaceAndPath("bento-sort", name));
    }

    private static <T> StreamCodec<RegistryFriendlyByteBuf, T> framed(
            StreamEncoder<RegistryFriendlyByteBuf, T> encoder,
            StreamDecoder<RegistryFriendlyByteBuf, T> decoder) {
        return StreamCodec.of((out, value) -> encodeFrame(out, value, encoder),
                in -> decodeFrame(in, decoder));
    }

    private static <T> void encodeFrame(RegistryFriendlyByteBuf out, T value,
            StreamEncoder<RegistryFriendlyByteBuf, T> encoder) {
        ByteBuf scratch = Unpooled.buffer(256, BODY_BUDGET);
        try {
            RegistryFriendlyByteBuf body = new RegistryFriendlyByteBuf(scratch, out.registryAccess());
            body.writeVarInt(VERSION);
            encoder.encode(body, value);
            out.writeVarInt(body.readableBytes());
            out.writeBytes(body);
        } catch (RuntimeException failure) {
            throw new EncoderException("Cannot encode bounded whole-deposit body", failure);
        } finally {
            scratch.release();
        }
    }

    private static <T> T decodeFrame(RegistryFriendlyByteBuf in,
            StreamDecoder<RegistryFriendlyByteBuf, T> decoder) {
        try {
            int size = bounded(in.readVarInt(), BODY_BUDGET, "body size");
            require(size > 0 && size <= in.readableBytes(), "body is empty or truncated");
            RegistryFriendlyByteBuf body = new RegistryFriendlyByteBuf(in.readSlice(size), in.registryAccess());
            require(body.readVarInt() == VERSION, "unsupported whole-deposit version");
            T value = decoder.decode(body);
            require(!body.isReadable(), "whole-deposit body has trailing bytes");
            require(!in.isReadable(), "whole-deposit frame has trailing bytes");
            return value;
        } catch (RuntimeException failure) {
            throw new DecoderException("Invalid bounded whole-deposit body", failure);
        }
    }

    private static void writeStock(RegistryFriendlyByteBuf out, Stock stock) {
        out.writeVarInt(stock.cells.size());
        for (ItemStack stack : stock.cells) {
            STACK_CODEC.encode(out, stack);
        }
        STACK_CODEC.encode(out, stock.source);
        STACK_CODEC.encode(out, stock.carried);
    }

    private static Stock readStock(RegistryFriendlyByteBuf in) {
        int size = bounded(in.readVarInt(), MAX_CELLS, "stock size");
        scopeSize(size);
        List<ItemStack> cells = new ArrayList<>(size);
        for (int cell = 0; cell < size; cell++) {
            cells.add(readStack(in));
        }
        return new Stock(cells, readStack(in), readStack(in));
    }

    private static ItemStack readStack(RegistryFriendlyByteBuf in) {
        int start = in.readerIndex();
        int count = bounded(in.readVarInt(), MAX_COUNT, "stock count");
        if (count > 0) {
            Item.STREAM_CODEC.decode(in);
            int types = BuiltInRegistries.DATA_COMPONENT_TYPE.size();
            int added = bounded(in.readVarInt(), types, "added component count");
            int removed = bounded(in.readVarInt(), types, "removed component count");
            require((long) added + removed <= types, "patch exceeds registered component types");
        }
        in.readerIndex(start);
        ItemStack stack = STACK_CODEC.decode(in);
        require(stack.getCount() == count, "stock count is not canonical");
        return stack;
    }

    private static List<ItemStack> copied(List<ItemStack> stacks) {
        List<ItemStack> copies = new ArrayList<>(stacks.size());
        for (ItemStack stack : stacks) {
            copies.add(copied(stack));
        }
        return List.copyOf(copies);
    }

    private static ItemStack copied(ItemStack stack) {
        Objects.requireNonNull(stack, "stack");
        bounded(stack.getCount(), MAX_COUNT, "stock count");
        return stack.copy();
    }

    private static void scopeSize(int size) {
        require(size == 27 || size == 54, "scope must be a native 27/54-cell chest");
    }

    private static int nonnegative(int value, String name) {
        require(value >= 0, name + " must be nonnegative");
        return value;
    }

    private static long positive(long value, String name) {
        require(value > 0, name + " must be positive");
        return value;
    }

    private static int bounded(int value, int maximum, String name) {
        require(value >= 0 && value <= maximum, name + " is out of range");
        return value;
    }

    private static void require(boolean condition, String message) {
        if (!condition) {
            throw new IllegalArgumentException(message);
        }
    }
}
