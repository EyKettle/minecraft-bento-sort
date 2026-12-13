package io.github.eykettle.bentosort.gametest;

import io.github.eykettle.bentosort.deposit.whole.WholeDepositWire.Hello;
import io.github.eykettle.bentosort.deposit.whole.WholeDepositWire.Offer;
import io.github.eykettle.bentosort.deposit.whole.WholeDepositWire.Reply;
import io.github.eykettle.bentosort.deposit.whole.WholeDepositWire.Request;
import io.github.eykettle.bentosort.deposit.whole.WholeDepositWire.Status;
import io.github.eykettle.bentosort.deposit.whole.WholeDepositWire.Stock;
import io.github.eykettle.bentosort.deposit.whole.WholeDepositWire.Target;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import io.netty.handler.codec.DecoderException;
import io.netty.handler.codec.EncoderException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Optional;
import java.util.function.Consumer;
import java.util.stream.IntStream;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemStackTemplate;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.BundleContents;

/** Real Minecraft codecs; these cases make no physical-network or server-application claim. */
public final class WholeDepositTests {
    private static final StreamCodec<RegistryFriendlyByteBuf, ItemStack> NATIVE_STACK =
            ItemStack.validatedStreamCodec(ItemStack.OPTIONAL_UNTRUSTED_STREAM_CODEC);

    @GameTest(maxTicks = 40)
    public void wire_round_trip_27(GameTestHelper helper) {
        roundTrips(helper, 27);
        helper.succeed();
    }

    @GameTest(maxTicks = 40)
    public void wire_round_trip_54(GameTestHelper helper) {
        roundTrips(helper, 54);
        helper.succeed();
    }

    @GameTest(maxTicks = 40)
    public void wire_stock_is_defensive(GameTestHelper helper) {
        ItemStack stored = named(5, "stored");
        ItemStack source = named(7, "source");
        List<ItemStack> cells = emptyCells(27);
        cells.set(0, stored);
        Stock stock = new Stock(cells, source, ItemStack.EMPTY);
        cells.set(0, ItemStack.EMPTY);
        stored.setCount(1);
        source.setCount(1);
        helper.assertTrue(stock.cells().get(0).getCount() == 5, "constructor copies cells");
        helper.assertTrue(stock.source().getCount() == 7, "constructor copies source");
        stock.cells().get(0).setCount(2);
        stock.source().setCount(2);
        helper.assertTrue(stock.cells().get(0).getCount() == 5, "cell getter copies stacks");
        helper.assertTrue(stock.source().getCount() == 7, "source getter copies stack");
        helper.succeed();
    }

    @GameTest(maxTicks = 40)
    public void wire_rejects_framing(GameTestHelper helper) {
        Hello hello = new Hello(7, 1);
        byte[] valid = encoded(helper, Hello.CODEC, hello);
        helper.assertTrue(decoded(helper, Hello.CODEC, valid).equals(hello), "framing control");
        rejected(helper, Hello.CODEC, Arrays.copyOf(valid, valid.length - 1), "truncated body");
        rejected(helper, Hello.CODEC, Arrays.copyOf(valid, valid.length + 1), "outer trailing byte");
        rejected(helper, Hello.CODEC, frame(helper, 2, out -> {
            out.writeVarInt(7);
            out.writeVarLong(1);
        }), "unknown version");
        rejected(helper, Hello.CODEC, frame(helper, 1, out -> {
            out.writeVarInt(7);
            out.writeVarLong(1);
            out.writeByte(0);
        }), "inner trailing byte");
        rejected(helper, Hello.CODEC, varIntBytes(-1), "negative frame size");
        rejected(helper, Hello.CODEC, varIntBytes(1_048_577), "over-budget frame");
        helper.succeed();
    }

    @GameTest(maxTicks = 40)
    public void wire_rejects_scope_and_sequence(GameTestHelper helper) {
        Offer offer = new Offer(7, 1, 3, IntStream.range(0, 27).boxed().toList());
        helper.assertTrue(decoded(helper, Offer.CODEC, encoded(helper, Offer.CODEC, offer)).equals(offer),
                "scope control");
        rejected(helper, Offer.CODEC, frame(helper, 1, out -> {
            out.writeVarInt(7);
            out.writeVarLong(1);
            out.writeVarLong(3);
            out.writeVarInt(27);
            for (int cell = 0; cell < 27; cell++) {
                out.writeVarInt(0);
            }
        }), "duplicate scope");
        rejected(helper, Offer.CODEC, frame(helper, 1, out -> {
            out.writeVarInt(7);
            out.writeVarLong(1);
            out.writeVarLong(0);
            out.writeVarInt(27);
            for (int cell = 0; cell < 27; cell++) {
                out.writeVarInt(cell);
            }
        }), "unsupported offer with scope");
        rejected(helper, Hello.CODEC, frame(helper, 1, out -> {
            out.writeVarInt(7);
            out.writeVarLong(0);
        }), "zero ticket");
        rejected(helper, Request.CODEC, frame(helper, 1, out -> {
            out.writeVarInt(7);
            out.writeVarLong(3);
            out.writeVarLong(0);
            out.writeVarInt(36);
        }), "zero sequence");
        helper.succeed();
    }

    @GameTest(maxTicks = 40)
    public void wire_rejects_reply_forms(GameTestHelper helper) {
        Reply control = decoded(helper, Reply.CODEC, rawReply(helper, 1, 0));
        helper.assertTrue(control.status() == Status.STALE_SESSION && control.after().isEmpty(),
                "reply-form control");
        Reply applied = decoded(helper, Reply.CODEC, rawReply(helper, 0, 1));
        helper.assertTrue(applied.status() == Status.APPLIED && applied.after().isPresent(),
                "applied-form control");
        rejected(helper, Reply.CODEC, rawReply(helper, 8, 0), "unknown reply status");
        rejected(helper, Reply.CODEC, rawReply(helper, 0, 0), "applied reply without stock");
        rejected(helper, Reply.CODEC, rawReply(helper, 0, 2), "noncanonical after flag");
        helper.succeed();
    }

    @GameTest(maxTicks = 40)
    public void wire_rejects_targets(GameTestHelper helper) {
        Stock before = simpleStock(27);
        Request valid = decoded(helper, Request.CODEC, rawTarget(helper, before, 1, 6, 0));
        helper.assertTrue(valid.target().get(0).equals(new Target(0, 6)), "raw target control");
        rejected(helper, Request.CODEC, rawTarget(helper, before, 29, 1, 0), "reference past source");
        rejected(helper, Request.CODEC, rawTarget(helper, before, 2, 1, 0), "reference to empty cell");
        rejected(helper, Request.CODEC, rawTarget(helper, before, 1, -1, 0), "negative target count");
        rejected(helper, Request.CODEC, rawTarget(helper, before, 1, 6, 1L << 27), "mask past scope");
        helper.succeed();
    }

    @GameTest(maxTicks = 40)
    public void wire_rejects_stack_and_patch_counts(GameTestHelper helper) {
        byte[] control = patchRequest(helper, 1, 0, 1);
        Request accepted = decoded(helper, Request.CODEC, control);
        helper.assertTrue(accepted.before().cells().get(0).getCount() == 1, "removed-patch control");
        rejected(helper, Request.CODEC, patchRequest(helper, -1, 0, 0), "negative stack count");
        rejected(helper, Request.CODEC, patchRequest(helper, 100, 0, 0), "stack count over 99");
        rejected(helper, Request.CODEC, patchRequest(helper, 1, -1, 1), "negative added patch count");
        rejected(helper, Request.CODEC, patchRequest(helper, 1, 1, -1), "negative removed patch count");
        int types = BuiltInRegistries.DATA_COMPONENT_TYPE.size();
        rejected(helper, Request.CODEC, patchRequest(helper, 1, types + 1, 0), "added count past registry");
        rejected(helper, Request.CODEC, patchRequest(helper, 1, types, 1), "combined count past registry");
        helper.succeed();
    }

    @GameTest(maxTicks = 40)
    public void wire_rejects_oversized_encoder(GameTestHelper helper) {
        ItemStack large = named(1, "x".repeat(24_000));
        byte[] nativeValue = encoded(helper, NATIVE_STACK, large);
        helper.assertTrue(nativeValue.length >= 24_000, "native field itself is valid and substantial");
        List<ItemStack> cells = new ArrayList<>(Collections.nCopies(54, large));
        Stock stock = new Stock(cells, new ItemStack(Items.STONE, 1), ItemStack.EMPTY);
        Request request = new Request(7, 3, 1, 63, stock,
                Collections.nCopies(54, new Target(-1, 0)), 0);
        boolean refused = false;
        try {
            encoded(helper, Request.CODEC, request);
        } catch (EncoderException expected) {
            refused = true;
        }
        helper.assertTrue(refused, "valid native fields together exceed the own-frame budget");
        helper.succeed();
    }

    private static void roundTrips(GameTestHelper helper, int size) {
        List<ItemStack> cells = emptyCells(size);
        cells.set(0, named(5, "a"));
        cells.set(1, named(4, "b"));
        ItemStack bag = new ItemStack(Items.BUNDLE, 1);
        bag.set(DataComponents.BUNDLE_CONTENTS, new BundleContents(List.of(
                ItemStackTemplate.fromNonEmptyStack(new ItemStack(Items.DIAMOND, 2)))));
        cells.set(2, bag);
        Stock before = new Stock(cells, named(7, "a"), ItemStack.EMPTY);
        List<Target> targets = new ArrayList<>(Collections.nCopies(size, new Target(-1, 0)));
        targets.set(0, new Target(0, 12));
        targets.set(1, new Target(1, 4));
        targets.set(2, new Target(2, 1));
        Request request = new Request(7, 3, 1, size + 9, before, targets, 1L << 2);
        Request decoded = decoded(helper, Request.CODEC, encoded(helper, Request.CODEC, request));
        helper.assertTrue(decoded.containerId() == 7 && decoded.epoch() == 3 && decoded.sequence() == 1,
                "request identity");
        helper.assertTrue(decoded.sourceSlot() == size + 9 && decoded.frozenMask() == 1L << 2,
                "source and protected mask");
        helper.assertTrue(decoded.target().equals(targets), "complete stock references");
        sameStock(helper, before, decoded.before());
        List<ItemStack> finalCells = before.cells();
        finalCells = new ArrayList<>(finalCells);
        finalCells.set(0, named(12, "a"));
        Stock after = new Stock(finalCells, ItemStack.EMPTY, ItemStack.EMPTY);
        Reply reply = new Reply(7, 3, 1, size + 9, Status.APPLIED, Optional.of(after));
        Reply decodedReply = decoded(helper, Reply.CODEC, encoded(helper, Reply.CODEC, reply));
        helper.assertTrue(decodedReply.status() == Status.APPLIED && decodedReply.sequence() == 1,
                "reply result");
        sameStock(helper, after, decodedReply.after().orElseThrow());
        Hello hello = new Hello(7, 9);
        helper.assertTrue(decoded(helper, Hello.CODEC, encoded(helper, Hello.CODEC, hello)).equals(hello),
                "hello ticket");
        Offer offer = new Offer(7, 9, 3, IntStream.range(0, size).boxed().toList());
        helper.assertTrue(decoded(helper, Offer.CODEC, encoded(helper, Offer.CODEC, offer)).equals(offer),
                "offered scope");
        Offer unavailable = new Offer(7, 9, 0, List.of());
        helper.assertTrue(decoded(helper, Offer.CODEC, encoded(helper, Offer.CODEC, unavailable))
                .equals(unavailable), "unsupported offer");
    }

    private static ItemStack named(int count, String name) {
        ItemStack stack = new ItemStack(Items.STONE, count);
        stack.set(DataComponents.CUSTOM_NAME, Component.literal(name));
        return stack;
    }

    private static List<ItemStack> emptyCells(int size) {
        return new ArrayList<>(Collections.nCopies(size, ItemStack.EMPTY));
    }

    private static Stock simpleStock(int size) {
        List<ItemStack> cells = emptyCells(size);
        cells.set(0, new ItemStack(Items.STONE, 5));
        return new Stock(cells, new ItemStack(Items.STONE, 1), ItemStack.EMPTY);
    }

    private static void sameStock(GameTestHelper helper, Stock expected, Stock actual) {
        helper.assertTrue(actual.cells().size() == expected.cells().size(), "full stock size");
        List<ItemStack> left = expected.cells();
        List<ItemStack> right = actual.cells();
        for (int cell = 0; cell < left.size(); cell++) {
            helper.assertTrue(ItemStack.matches(left.get(cell), right.get(cell)), "native cell " + cell);
        }
        helper.assertTrue(ItemStack.matches(expected.source(), actual.source()), "native source");
        helper.assertTrue(ItemStack.matches(expected.carried(), actual.carried()), "native carried");
    }

    private static RegistryFriendlyByteBuf buffer(GameTestHelper helper, ByteBuf raw) {
        return new RegistryFriendlyByteBuf(raw, helper.getLevel().registryAccess());
    }

    private static <T> byte[] encoded(GameTestHelper helper,
            StreamCodec<RegistryFriendlyByteBuf, T> codec, T value) {
        ByteBuf raw = Unpooled.buffer();
        try {
            codec.encode(buffer(helper, raw), value);
            byte[] bytes = new byte[raw.readableBytes()];
            raw.getBytes(0, bytes);
            return bytes;
        } finally {
            raw.release();
        }
    }

    private static <T> T decoded(GameTestHelper helper,
            StreamCodec<RegistryFriendlyByteBuf, T> codec, byte[] bytes) {
        ByteBuf raw = Unpooled.wrappedBuffer(bytes);
        try {
            return codec.decode(buffer(helper, raw));
        } finally {
            raw.release();
        }
    }

    private static <T> void rejected(GameTestHelper helper,
            StreamCodec<RegistryFriendlyByteBuf, T> codec, byte[] bytes, String reason) {
        boolean rejected = false;
        try {
            decoded(helper, codec, bytes);
        } catch (DecoderException expected) {
            rejected = true;
        }
        helper.assertTrue(rejected, reason);
    }

    private static byte[] frame(GameTestHelper helper, int version,
            Consumer<RegistryFriendlyByteBuf> writer) {
        ByteBuf bodyRaw = Unpooled.buffer();
        ByteBuf framedRaw = Unpooled.buffer();
        try {
            RegistryFriendlyByteBuf body = buffer(helper, bodyRaw);
            body.writeVarInt(version);
            writer.accept(body);
            RegistryFriendlyByteBuf framed = buffer(helper, framedRaw);
            framed.writeVarInt(body.readableBytes());
            framed.writeBytes(body);
            byte[] bytes = new byte[framedRaw.readableBytes()];
            framedRaw.getBytes(0, bytes);
            return bytes;
        } finally {
            bodyRaw.release();
            framedRaw.release();
        }
    }

    private static byte[] varIntBytes(int value) {
        ByteBuf raw = Unpooled.buffer();
        try {
            net.minecraft.network.VarInt.write(raw, value);
            byte[] bytes = new byte[raw.readableBytes()];
            raw.getBytes(0, bytes);
            return bytes;
        } finally {
            raw.release();
        }
    }

    private static void requestHeader(RegistryFriendlyByteBuf out) {
        out.writeVarInt(7);
        out.writeVarLong(3);
        out.writeVarLong(1);
        out.writeVarInt(36);
    }

    private static void writeStock(RegistryFriendlyByteBuf out, Stock stock) {
        List<ItemStack> cells = stock.cells();
        out.writeVarInt(cells.size());
        for (ItemStack cell : cells) {
            NATIVE_STACK.encode(out, cell);
        }
        NATIVE_STACK.encode(out, stock.source());
        NATIVE_STACK.encode(out, stock.carried());
    }

    private static byte[] rawReply(GameTestHelper helper, int status, int afterFlag) {
        return frame(helper, 1, out -> {
            requestHeader(out);
            out.writeVarInt(status);
            out.writeByte(afterFlag);
            if (afterFlag != 0) {
                writeStock(out, simpleStock(27));
            }
        });
    }

    private static byte[] rawTarget(GameTestHelper helper, Stock stock,
            int firstReference, int firstCount, long mask) {
        return frame(helper, 1, out -> {
            requestHeader(out);
            writeStock(out, stock);
            out.writeVarInt(27);
            for (int cell = 0; cell < 27; cell++) {
                out.writeVarInt(cell == 0 ? firstReference : 0);
                out.writeVarInt(cell == 0 ? firstCount : 0);
            }
            out.writeLong(mask);
        });
    }

    private static byte[] patchRequest(GameTestHelper helper, int stackCount, int added, int removed) {
        byte[] entry = singleComponentEntry(helper);
        return frame(helper, 1, out -> {
            requestHeader(out);
            out.writeVarInt(27);
            out.writeVarInt(stackCount);
            if (stackCount > 0) {
                Item.STREAM_CODEC.encode(out, new ItemStack(Items.STONE, 1).typeHolder());
                out.writeVarInt(added);
                out.writeVarInt(removed);
                for (int component = 0; component < added; component++) {
                    out.writeBytes(entry);
                }
                for (int component = 0; component < removed; component++) {
                    DataComponentType.STREAM_CODEC.encode(out, DataComponents.CUSTOM_NAME);
                }
            }
            for (int cell = 1; cell < 27; cell++) {
                out.writeVarInt(0);
            }
            out.writeVarInt(0);
            out.writeVarInt(0);
            out.writeVarInt(27);
            for (int cell = 0; cell < 27; cell++) {
                out.writeVarInt(cell == 0 ? 1 : 0);
                out.writeVarInt(cell == 0 ? 1 : 0);
            }
            out.writeLong(0);
        });
    }

    private static byte[] singleComponentEntry(GameTestHelper helper) {
        ByteBuf raw = Unpooled.wrappedBuffer(encoded(helper, NATIVE_STACK, named(1, "x")));
        try {
            RegistryFriendlyByteBuf in = buffer(helper, raw);
            int count = in.readVarInt();
            Item.STREAM_CODEC.decode(in);
            int added = in.readVarInt();
            int removed = in.readVarInt();
            helper.assertTrue(count == 1 && added == 1 && removed == 0, "native component-entry control");
            byte[] bytes = new byte[in.readableBytes()];
            in.readBytes(bytes);
            return bytes;
        } finally {
            raw.release();
        }
    }
}
