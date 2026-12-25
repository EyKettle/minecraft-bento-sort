package io.github.eykettle.bentosort.gametest;

import io.github.eykettle.bentosort.deposit.DepositMode;
import io.github.eykettle.bentosort.deposit.DifferentialDepositPolicy;
import io.github.eykettle.bentosort.deposit.WholeDepositPlanner;
import io.github.eykettle.bentosort.deposit.whole.BlockEntityChangeAccess;
import io.github.eykettle.bentosort.deposit.whole.ChestStockAccess;
import io.github.eykettle.bentosort.deposit.whole.NativeDepositProbe;
import io.github.eykettle.bentosort.deposit.whole.WholeDepositClient;
import io.github.eykettle.bentosort.deposit.whole.WholeDepositServer;
import io.github.eykettle.bentosort.deposit.whole.WholeDepositSnapshot;
import io.github.eykettle.bentosort.deposit.whole.WholeDepositWire.Hello;
import io.github.eykettle.bentosort.deposit.whole.WholeDepositWire.Offer;
import io.github.eykettle.bentosort.deposit.whole.WholeDepositWire.Reply;
import io.github.eykettle.bentosort.deposit.whole.WholeDepositWire.Request;
import io.github.eykettle.bentosort.deposit.whole.WholeDepositWire.Status;
import io.github.eykettle.bentosort.deposit.whole.WholeDepositWire.Stock;
import io.github.eykettle.bentosort.deposit.whole.WholeDepositWire.Target;
import io.github.eykettle.bentosort.plan.FrozenCells;
import io.github.eykettle.bentosort.plan.LayoutSettings;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import java.lang.reflect.Field;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.CompoundContainer;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.ContainerSynchronizer;
import net.minecraft.world.inventory.RemoteSlot;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.ChestBlockEntity;

/** Native server application and call observation; this is not a physical network benchmark. */
public final class WholeDepositAuthorityTests {
    @GameTest(maxTicks = 40)
    public void apply_27(GameTestHelper helper) {
        Fixture fixture = simple(helper, 27);
        fixture.applied(fixture.request(1));
        helper.succeed();
    }

    @GameTest(maxTicks = 40)
    public void apply_54(GameTestHelper helper) {
        Fixture fixture = simple(helper, 54);
        fixture.applied(fixture.request(1));
        helper.succeed();
    }

    @GameTest(maxTicks = 40)
    public void untouched_empty_read_set(GameTestHelper helper) {
        Fixture fixture = simple(helper, 27);
        Request request = fixture.request(1);
        fixture.storage.setItem(1, new ItemStack(Items.DIAMOND));
        fixture.refused(request, Status.STALE_STOCK);
        helper.assertTrue(fixture.storage.getItem(1).is(Items.DIAMOND), "changed neighbor survives");
        helper.succeed();
    }

    @GameTest(maxTicks = 40)
    public void changed_source_read_set(GameTestHelper helper) {
        Fixture fixture = simple(helper, 27);
        Request request = fixture.request(1);
        fixture.player.getInventory().setItem(9, new ItemStack(Items.STONE, 4));
        fixture.refused(request, Status.STALE_STOCK);
        helper.succeed();
    }

    @GameTest(maxTicks = 40)
    public void switched_menu_same_id(GameTestHelper helper) {
        Fixture fixture = simple(helper, 27);
        Request request = fixture.request(1);
        SimpleContainer other = new SimpleContainer(27);
        fixture.player.containerMenu = ChestMenu.threeRows(7, fixture.player.getInventory(), other);
        fixture.refused(request, Status.STALE_SESSION);
        helper.assertTrue(other.isEmpty(), "same numeric id does not select another menu");
        helper.succeed();
    }

    @GameTest(maxTicks = 40)
    public void duplicate_has_no_write(GameTestHelper helper) {
        Fixture fixture = simple(helper, 27);
        Request request = fixture.request(1);
        fixture.applied(request);
        fixture.writes.clear();
        fixture.refused(request, Status.DUPLICATE);
        helper.succeed();
    }

    @GameTest(maxTicks = 40)
    public void out_of_order_preserves_next_input(GameTestHelper helper) {
        Fixture fixture = simple(helper, 27);
        fixture.refused(fixture.request(2), Status.OUT_OF_ORDER);
        fixture.applied(fixture.request(1));
        helper.succeed();
    }

    @GameTest(maxTicks = 40)
    public void native_item_limit(GameTestHelper helper) {
        Fixture fixture = simple(helper, 27);
        fixture.storage.setItem(0, new ItemStack(Items.DIAMOND_SWORD));
        fixture.player.getInventory().setItem(9, new ItemStack(Items.DIAMOND_SWORD));
        Request original = fixture.request(1);
        List<Target> target = new ArrayList<>(original.target());
        target.set(0, new Target(0, 2));
        fixture.refused(new Request(7, fixture.epoch, 1, 27,
                original.before(), target, 0), Status.INVALID_PLAN);
        helper.succeed();
    }

    @GameTest(maxTicks = 40)
    public void frozen_cell_survives(GameTestHelper helper) {
        Fixture fixture = simple(helper, 27);
        Request original = fixture.request(1);
        List<Target> target = new ArrayList<>(original.target());
        target.set(1, target.get(26));
        target.set(26, new Target(-1, 0));
        fixture.refused(new Request(7, fixture.epoch, 1, 27,
                original.before(), target, 1L << 26), Status.INVALID_PLAN);
        helper.succeed();
    }

    @GameTest(maxTicks = 40)
    public void storage_is_not_source(GameTestHelper helper) {
        Fixture fixture = simple(helper, 27);
        Request original = fixture.request(1);
        fixture.refused(new Request(7, fixture.epoch, 1, 0,
                original.before(), original.target(), 0), Status.INVALID_PLAN);
        helper.succeed();
    }

    @GameTest(maxTicks = 40)
    public void unknown_slot_before_callbacks(GameTestHelper helper) {
        Fixture fixture = simple(helper, 27);
        AtomicInteger callbacks = new AtomicInteger();
        Slot previous = fixture.menu.slots.get(0);
        Slot unknown = new Slot(fixture.storage, 0, previous.x, previous.y) {
            @Override
            public boolean mayPlace(ItemStack stack) {
                callbacks.incrementAndGet();
                return true;
            }
        };
        unknown.index = 0;
        fixture.menu.slots.set(0, unknown);
        helper.assertTrue(fixture.server.hello(new Hello(7, 2)).epoch() == 0,
                "unknown slot is not offered");
        helper.assertTrue(callbacks.get() == 0, "unknown callback was not invoked");
        helper.succeed();
    }

    @GameTest(maxTicks = 40)
    public void aliased_inventory_address(GameTestHelper helper) {
        Fixture fixture = simple(helper, 27);
        Slot previous = fixture.menu.slots.get(28);
        Slot alias = new Slot(fixture.player.getInventory(), 9, previous.x, previous.y);
        alias.index = 28;
        fixture.menu.slots.set(28, alias);
        helper.assertTrue(fixture.server.hello(new Hello(7, 2)).epoch() == 0,
                "two menu slots do not name one source address");
        helper.succeed();
    }

    @GameTest(maxTicks = 40)
    public void physical_chest_publication(GameTestHelper helper) {
        Fixture fixture = physical(helper, false);
        fixture.requireCompletePublication = true;
        fixture.applied(fixture.request(1));
        helper.assertTrue(fixture.publications.equals(List.of(fixture.entities.get(0),
                fixture.entities.get(0))), "native setter and slot notification retained");
        helper.succeed();
    }

    @GameTest(maxTicks = 40)
    public void double_chest_publication_order(GameTestHelper helper) {
        Fixture fixture = physical(helper, true);
        fixture.requireCompletePublication = true;
        fixture.applied(fixture.request(1));
        BlockEntity first = fixture.entities.get(0);
        BlockEntity second = fixture.entities.get(1);
        helper.assertTrue(fixture.publications.equals(List.of(first, first, second)),
                "compound native notification order and count");
        helper.succeed();
    }

    @GameTest(maxTicks = 40)
    public void identical_compound_leaves(GameTestHelper helper) {
        ChestBlockEntity chest = chest(helper, new BlockPos(1, 1, 1));
        ServerPlayer player = player(helper, chest.getBlockPos());
        Fixture fixture = new Fixture(helper, player, new CompoundContainer(chest, chest),
                List.of(chest), false);
        helper.assertTrue(fixture.epoch == 0, "aliased physical leaf is not offered");
        helper.succeed();
    }

    @GameTest(maxTicks = 40)
    public void shared_physical_stock(GameTestHelper helper) throws ReflectiveOperationException {
        ChestBlockEntity first = chest(helper, new BlockPos(1, 1, 1));
        ChestBlockEntity second = chest(helper, new BlockPos(1, 1, 2));
        Field items = ChestBlockEntity.class.getDeclaredField("items");
        items.setAccessible(true);
        items.set(second, ((ChestStockAccess) first).bento$items());
        Fixture fixture = new Fixture(helper, player(helper, first.getBlockPos()),
                new CompoundContainer(first, second), List.of(first, second), false);
        helper.assertTrue(fixture.epoch == 0, "distinct entities do not share one stock list");
        helper.succeed();
    }

    @GameTest(maxTicks = 40)
    public void publication_failure_clears_scope(GameTestHelper helper) {
        Fixture fixture = physical(helper, false);
        fixture.failFirstPublication = true;
        Reply reply = fixture.submit(fixture.request(1));
        helper.assertTrue(reply.status() == Status.UNKNOWN, "publication failure is not success");
        helper.assertTrue(fixture.storage.getItem(0).getCount() == 8
                && fixture.player.getInventory().getItem(9).isEmpty(), "no claimed rollback");
        helper.assertTrue(fixture.publications.size() == 2, "later queued notification attempted");
        fixture.outsidePublication();
        helper.assertTrue(fixture.publications.size() == 3, "outside scope notification is native");
        fixture.refused(fixture.request(2), Status.STALE_SESSION);
        helper.succeed();
    }

    @GameTest(maxTicks = 40)
    public void partial_setter_failure_clears_scope(GameTestHelper helper) {
        Fixture fixture = physical(helper, false);
        Stock before = fixture.stock();
        fixture.failSourceWrite = true;
        Reply reply = fixture.submit(fixture.request(1));
        helper.assertTrue(reply.status() == Status.UNKNOWN, "partial setter is unconfirmed");
        same(helper, before, fixture.stock());
        same(helper, before, reply.after().orElseThrow());
        helper.assertTrue(fixture.publications.size() == 4, "write and restoration both notify");
        fixture.failSourceWrite = false;
        fixture.outsidePublication();
        helper.assertTrue(fixture.publications.size() == 5, "scope removed after native failure");
        helper.succeed();
    }

    @GameTest(maxTicks = 40)
    public void synchronization_failure_is_unknown(GameTestHelper helper) {
        Fixture fixture = physical(helper, false);
        fixture.sync.failNextChange = true;
        Reply reply = fixture.submit(fixture.request(1));
        helper.assertTrue(reply.status() == Status.UNKNOWN, "failed synchronization is not applied");
        helper.assertTrue(fixture.player.getInventory().getItem(9).isEmpty(), "no original replay");
        fixture.outsidePublication();
        helper.assertTrue(fixture.publications.size() == 3, "sync failure does not retain scope");
        helper.succeed();
    }

    @GameTest(maxTicks = 40)
    public void off_thread_request_has_no_write(GameTestHelper helper) throws InterruptedException {
        Fixture fixture = simple(helper, 27);
        Request request = fixture.request(1);
        AtomicReference<Reply> reply = new AtomicReference<>();
        Thread thread = new Thread(() -> reply.set(fixture.server.apply(request)));
        thread.start();
        thread.join(1000);
        helper.assertTrue(!thread.isAlive() && reply.get() != null
                && reply.get().status() == Status.UNKNOWN, "off-thread authority denied");
        helper.assertTrue(fixture.storage.getItem(0).getCount() == 3
                && fixture.player.getInventory().getItem(9).getCount() == 5, "no off-thread mutation");
        fixture.applied(request);
        helper.succeed();
    }

    @GameTest(maxTicks = 40)
    public void client_canonical_targets(GameTestHelper helper) {
        for (int size : List.of(27, 54)) {
            Flow flow = new Flow(simple(helper, size), false);
            helper.assertTrue(flow.shift(size, false), "negotiated input is claimed");
            helper.assertTrue(flow.requests.size() == 1, "one canonical request");
            Request request = flow.requests.getFirst();
            helper.assertTrue(request.target().get(0).equals(new Target(size, 5)),
                    "empty-box first target references the complete source");
            for (int cell = 1; cell < size; cell++) {
                helper.assertTrue(request.target().get(cell).equals(new Target(-1, 0)),
                        "canonical empty remainder " + cell);
            }
            flow.deliver(0);
            helper.assertTrue(flow.client.idle() && flow.completed == 1 && flow.originals == 0,
                    "one completed custom transfer");
            for (int cell = 0; cell < size; cell++) {
                ItemStack expected = cell == 0 ? new ItemStack(Items.STONE, 5) : ItemStack.EMPTY;
                helper.assertTrue(ItemStack.matches(expected, flow.nativeFixture.storage.getItem(cell)),
                        "canonical native cell " + cell);
            }
            helper.assertTrue(flow.nativeFixture.player.getInventory().getItem(9).isEmpty(),
                    "the whole source was accepted");
        }
        helper.succeed();
    }

    @GameTest(maxTicks = 40)
    public void client_busy_cursor_keeps_the_session(GameTestHelper helper) {
        Flow flow = new Flow(simple(helper, 27), false);
        flow.mirrorMenu.setCarried(new ItemStack(Items.DIRT));
        helper.assertTrue(!flow.shift(27, false) && flow.requests.isEmpty(),
                "an occupied cursor leaves the input to the usual route");
        flow.mirrorMenu.setCarried(ItemStack.EMPTY);
        helper.assertTrue(flow.shift(27, false) && flow.requests.size() == 1,
                "the next eligible transfer still has its session");
        flow.deliver(0);
        helper.assertTrue(flow.completed == 1 && flow.cancelled == 0, "one complete transfer");
        helper.succeed();
    }

    @GameTest(maxTicks = 40)
    public void client_superseded_stock_does_not_block_future_deposits(GameTestHelper helper) {
        Flow flow = new Flow(simple(helper, 27), false);
        helper.assertTrue(flow.shift(27, true) && flow.shift(28, true), "two inputs are owned");
        flow.nativeFixture.storage.setItem(1, new ItemStack(Items.DIRT));
        flow.nativeFixture.menu.broadcastChanges();
        flow.deliver(0);
        for (int tick = 0; tick < 200; tick++) {
            flow.client.update();
        }
        helper.assertTrue(flow.client.idle() && flow.cancelled == 1
                && flow.requests.size() == 1 && flow.originals == 0,
                "superseded stock cancels the queue without replay");
        helper.assertTrue(flow.shift(28, true) && flow.requests.size() == 2,
                "a new input can use a fresh offer");
        flow.deliver(1);
        helper.assertTrue(flow.completed == 1 && flow.client.idle(), "new input completes");
        helper.succeed();
    }

    @GameTest(maxTicks = 40)
    public void client_fifo_actual_sync(GameTestHelper helper) {
        Flow flow = new Flow(simple(helper, 27), false);
        flow.holdSync = true;
        helper.assertTrue(flow.shift(27, false) && flow.shift(28, false), "two inputs are owned");
        helper.assertTrue(flow.requests.size() == 1, "only one input is in flight");
        flow.deliver(0);
        helper.assertTrue(flow.requests.size() == 1 && flow.completed == 0 && !flow.client.idle(),
                "a reply does not manufacture native stock");
        for (int tick = 1; tick < 100; tick++) {
            flow.client.update();
        }
        flow.releaseSync();
        flow.client.update();
        helper.assertTrue(flow.requests.size() == 2 && flow.completed == 1,
                "actual sync admits the next queued input");
        Request next = flow.requests.get(1);
        helper.assertTrue(next.sequence() == 2 && next.before().cells().get(0).getCount() == 5
                && next.before().source().getCount() == 2, "fresh next-input read set");
        flow.deliver(0);
        helper.assertTrue(flow.requests.size() == 2 && flow.completed == 1,
                "duplicate earlier delivery does not consume the next request");
        flow.deliver(1);
        helper.assertTrue(flow.client.idle() && flow.completed == 2 && flow.originals == 0,
                "both custom inputs finish once");
        for (int cell = 0; cell < 27; cell++) {
            ItemStack expected = cell == 0 ? new ItemStack(Items.STONE, 7) : ItemStack.EMPTY;
            helper.assertTrue(ItemStack.matches(expected, flow.nativeFixture.storage.getItem(cell)),
                    "canonical kind total after FIFO " + cell);
        }
        helper.assertTrue(flow.nativeFixture.player.getInventory().getItem(9).isEmpty()
                && flow.nativeFixture.player.getInventory().getItem(10).isEmpty(), "both sources empty");
        helper.succeed();
    }

    @GameTest(maxTicks = 40)
    public void client_cancelled_never_replays(GameTestHelper helper) {
        Fixture physical = physical(helper, false);
        Flow unknown = new Flow(physical, false);
        physical.failSourceWrite = true;
        helper.assertTrue(unknown.shift(27, true), "custom input is owned");
        helper.assertTrue(unknown.replies.getFirst().status() == Status.UNKNOWN,
                "real native partial failure reaches the client");
        unknown.deliver(0);
        unknown.client.update();
        helper.assertTrue(unknown.client.idle() && unknown.cancelled == 1
                && unknown.originals == 0 && unknown.completed == 0, "unknown never replays original");
        helper.assertTrue(physical.storage.getItem(0).isEmpty()
                && physical.player.getInventory().getItem(9).getCount() == 5,
                "a failed source write does not duplicate the deposited stack");
        physical.failSourceWrite = false;
        helper.assertTrue(unknown.shift(27, false) && unknown.requests.size() == 2,
                "a new input uses a fresh session after an unconfirmed write");
        unknown.deliver(0);
        helper.assertTrue(!unknown.client.idle(), "a late reply cannot cancel the new transfer");
        unknown.deliver(1);
        helper.assertTrue(unknown.completed == 1 && unknown.originals == 0
                && physical.storage.getItem(0).getCount() == 5
                && physical.player.getInventory().getItem(9).isEmpty(), "fresh input applies once");

        Flow changed = new Flow(simple(helper, 27), false);
        helper.assertTrue(changed.shift(27, true) && changed.shift(28, true), "two owned inputs");
        changed.mirrorPlayer.containerMenu = ChestMenu.threeRows(7,
                changed.mirrorPlayer.getInventory(), new SimpleContainer(27));
        changed.client.update();
        changed.deliver(0);
        helper.assertTrue(changed.client.idle() && changed.cancelled == 1
                && changed.requests.size() == 1 && changed.originals == 0,
                "same numeric menu id cannot retain or replay queued intent");
        helper.succeed();
    }

    @GameTest(maxTicks = 40)
    public void client_capacity_refresh(GameTestHelper helper) {
        Flow denied = new Flow(simple(helper, 27), true);
        helper.assertTrue(denied.shift(27, false), "capacity input is claimed");
        helper.assertTrue(denied.client.idle() && denied.locals.size() == 1
                && denied.locals.getFirst() instanceof WholeDepositPlanner.Result.Capacity
                && denied.requests.isEmpty() && denied.originals == 0,
                "disabled fallback is one local refusal with no move");
        helper.assertTrue(denied.nativeFixture.storage.getItem(0).getCount() == 63
                && denied.nativeFixture.player.getInventory().getItem(9).getCount() == 64,
                "capacity refusal leaves native cargo alone");

        Flow original = new Flow(simple(helper, 27), true);
        original.holdOffers = true;
        original.afterOriginal = () -> helper.assertTrue(original.shift(27, true),
                "reentrant next input is queued, not prematurely planned");
        helper.assertTrue(original.shift(27, true), "one original fallback is owned");
        helper.assertTrue(original.originals == 1 && original.requests.isEmpty()
                && original.locals.isEmpty() && !original.client.idle(),
                "silent original waits for a renewed native scope");
        helper.assertTrue(original.heldOffer != null && original.heldOffer.ticket() == 2,
                "new ticket separates the original-action barrier");
        original.releaseOffer();
        helper.assertTrue(original.originals == 2 && original.client.idle()
                && original.requests.isEmpty() && original.locals.isEmpty(),
                "each input uses at most its original action, without follow-up sort");
        for (int cell = 0; cell < 27; cell++) {
            helper.assertTrue(original.nativeFixture.storage.getItem(cell).getCount() == 64,
                    "only the native partial move filled remaining capacity " + cell);
        }
        helper.assertTrue(original.nativeFixture.player.getInventory().getItem(9).getCount() == 63,
                "the native remainder survives the next no-op original action");
        helper.succeed();
    }

    private static Fixture simple(GameTestHelper helper, int size) {
        return new Fixture(helper, player(helper, null), new SimpleContainer(size), List.of(), true);
    }

    private static Fixture physical(GameTestHelper helper, boolean doubled) {
        ChestBlockEntity first = chest(helper, new BlockPos(1, 1, 1));
        ServerPlayer player = player(helper, first.getBlockPos());
        if (!doubled) {
            return new Fixture(helper, player, first, List.of(first), true);
        }
        ChestBlockEntity second = chest(helper, new BlockPos(1, 1, 2));
        return new Fixture(helper, player, new CompoundContainer(first, second), List.of(first, second), true);
    }

    private static ChestBlockEntity chest(GameTestHelper helper, BlockPos position) {
        helper.setBlock(position, Blocks.CHEST);
        ChestBlockEntity chest = helper.getBlockEntity(position, ChestBlockEntity.class);
        helper.assertTrue(chest instanceof BlockEntityChangeAccess && chest instanceof ChestStockAccess,
                "actual native hooks installed");
        return chest;
    }

    private static ServerPlayer player(GameTestHelper helper, BlockPos near) {
        ServerPlayer player = (ServerPlayer) helper.makeMockServerPlayer(GameType.SURVIVAL);
        if (near != null) {
            player.setPos(near.getX() + 0.5, near.getY() + 0.5, near.getZ() + 0.5);
        }
        return player;
    }

    private static <T> T exchange(GameTestHelper helper, StreamCodec<RegistryFriendlyByteBuf, T> codec, T value) {
        ByteBuf raw = Unpooled.buffer();
        try {
            RegistryFriendlyByteBuf buffer = new RegistryFriendlyByteBuf(raw, helper.getLevel().registryAccess());
            codec.encode(buffer, value);
            return codec.decode(buffer);
        } finally {
            raw.release();
        }
    }

    private static void same(GameTestHelper helper, Stock expected, Stock actual) {
        helper.assertTrue(expected.cells().size() == actual.cells().size()
                && ItemStack.matches(expected.source(), actual.source())
                && ItemStack.matches(expected.carried(), actual.carried()), "stock source/carried");
        List<ItemStack> left = expected.cells();
        List<ItemStack> right = actual.cells();
        for (int cell = 0; cell < left.size(); cell++) {
            helper.assertTrue(ItemStack.matches(left.get(cell), right.get(cell)), "stock cell " + cell);
        }
    }

    private static final class Fixture {
        private final GameTestHelper helper;
        private final ServerPlayer player;
        private final Container storage;
        private final ChestMenu menu;
        private final WholeDepositServer server;
        private final Capture sync = new Capture();
        private final List<BlockEntity> entities;
        private final List<Integer> writes = new ArrayList<>();
        private final List<BlockEntity> publications = new ArrayList<>();
        private final long epoch;
        private boolean requireCompletePublication;
        private boolean failFirstPublication;
        private boolean failSourceWrite;

        private Fixture(GameTestHelper helper, ServerPlayer player, Container storage,
                List<BlockEntity> entities, boolean supported) {
            this.helper = helper;
            this.player = player;
            this.storage = storage;
            this.entities = List.copyOf(entities);
            int size = storage.getContainerSize();
            storage.setItem(0, new ItemStack(Items.STONE, 3));
            storage.setItem(size - 1, new ItemStack(Items.DIRT, 7));
            player.getInventory().setItem(9, new ItemStack(Items.STONE, 5));
            menu = size == 27 ? ChestMenu.threeRows(7, player.getInventory(), storage)
                    : ChestMenu.sixRows(7, player.getInventory(), storage);
            player.containerMenu = menu;
            menu.setSynchronizer(sync);
            server = new WholeDepositServer(player);
            Hello hello = exchange(helper, Hello.CODEC, new Hello(7, 1));
            Offer offer = exchange(helper, Offer.CODEC, server.hello(hello));
            epoch = offer.epoch();
            if (supported) {
                helper.assertTrue(epoch > 0 && offer.slots().size() == size, "known native offer");
            }
        }

        private Stock stock() {
            List<ItemStack> cells = new ArrayList<>();
            for (int cell = 0; cell < storage.getContainerSize(); cell++) {
                cells.add(storage.getItem(cell).copy());
            }
            return new Stock(cells, menu.slots.get(storage.getContainerSize()).getItem().copy(),
                    menu.getCarried().copy());
        }

        private Request request(long sequence) {
            Stock before = stock();
            List<Target> target = new ArrayList<>();
            List<ItemStack> cells = before.cells();
            for (int cell = 0; cell < cells.size(); cell++) {
                target.add(cells.get(cell).isEmpty() ? new Target(-1, 0)
                        : new Target(cell, cells.get(cell).getCount()));
            }
            target.set(0, new Target(0, before.cells().get(0).getCount() + before.source().getCount()));
            return new Request(7, epoch, sequence, cells.size(), before, target, 0);
        }

        private Reply submit(Request request) {
            try (NativeDepositProbe.Scope scope = NativeDepositProbe.observe(this::write, this::publish)) {
                return exchange(helper, Reply.CODEC, server.apply(exchange(helper, Request.CODEC, request)));
            }
        }

        private void applied(Request request) {
            Reply reply = submit(request);
            helper.assertTrue(reply.status() == Status.APPLIED && reply.after().isPresent(), "native applied");
            List<ItemStack> expected = request.before().cells();
            expected = new ArrayList<>(expected);
            expected.set(0, request.before().cells().get(0).copyWithCount(
                    request.before().cells().get(0).getCount() + request.before().source().getCount()));
            same(helper, new Stock(expected, ItemStack.EMPTY, request.before().carried()), stock());
            same(helper, stock(), reply.after().orElseThrow());
            helper.assertTrue(writes.equals(List.of(0, storage.getContainerSize())), "only delta/source written");
            for (int cell = 0; cell < storage.getContainerSize(); cell++) {
                helper.assertTrue(ItemStack.matches(sync.items.get(cell), storage.getItem(cell)),
                        "native synchronized cell " + cell);
            }
            helper.assertTrue(sync.items.get(storage.getContainerSize()).isEmpty(), "native synchronized source");
        }

        private void refused(Request request, Status status) {
            Stock before = stock();
            int count = writes.size();
            Reply reply = submit(request);
            helper.assertTrue(reply.status() == status, "native rejection " + status + ": " + reply.status());
            same(helper, before, stock());
            helper.assertTrue(writes.size() == count, "rejection has no native Slot.set");
        }

        private void write(Slot slot) {
            if (slot.container == storage || slot.container == player.getInventory()) {
                writes.add(slot.index);
                if (failSourceWrite && slot.index == storage.getContainerSize()) {
                    throw new IllegalStateException("Test native source setter failure");
                }
            }
        }

        private void publish(BlockEntity entity) {
            if (!entities.contains(entity)) {
                return;
            }
            publications.add(entity);
            if (requireCompletePublication) {
                helper.assertTrue(storage.getItem(0).getCount() == 8
                        && player.getInventory().getItem(9).isEmpty(), "complete stock before first publication");
            }
            if (failFirstPublication && publications.size() == 1) {
                throw new IllegalStateException("Test native publication failure");
            }
        }

        private void outsidePublication() {
            try (NativeDepositProbe.Scope scope = NativeDepositProbe.observe(this::write, this::publish)) {
                entities.get(0).setChanged();
            }
        }
    }

    /** An ordered isolated link using native menus, codecs and actual synchronizer callbacks. */
    private static final class Flow implements WholeDepositClient.Transport,
            WholeDepositClient.Observer, ContainerSynchronizer {
        private final Fixture nativeFixture;
        private final ServerPlayer mirrorPlayer;
        private final ChestMenu mirrorMenu;
        private final WholeDepositClient client;
        private final ArrayDeque<Runnable> synchronizedChanges = new ArrayDeque<>();
        private final List<Request> requests = new ArrayList<>();
        private final List<Reply> replies = new ArrayList<>();
        private final List<WholeDepositPlanner.Result> locals = new ArrayList<>();
        private boolean holdSync;
        private boolean holdOffers;
        private Offer heldOffer;
        private Runnable afterOriginal;
        private int originals;
        private int completed;
        private int cancelled;

        private Flow(Fixture nativeFixture, boolean full) {
            this.nativeFixture = nativeFixture;
            int size = nativeFixture.storage.getContainerSize();
            for (int cell = 0; cell < size; cell++) {
                nativeFixture.storage.setItem(cell, full
                        ? new ItemStack(Items.STONE, cell == 0 ? 63 : 64) : ItemStack.EMPTY);
            }
            nativeFixture.player.getInventory().setItem(9, new ItemStack(Items.STONE, full ? 64 : 5));
            nativeFixture.player.getInventory().setItem(10, new ItemStack(Items.STONE, 2));
            mirrorPlayer = player(nativeFixture.helper, null);
            SimpleContainer mirror = new SimpleContainer(size);
            mirrorMenu = size == 27 ? ChestMenu.threeRows(7, mirrorPlayer.getInventory(), mirror)
                    : ChestMenu.sixRows(7, mirrorPlayer.getInventory(), mirror);
            mirrorPlayer.containerMenu = mirrorMenu;
            nativeFixture.menu.setSynchronizer(this);
            WholeDepositClient.Protection protection = new WholeDepositClient.Protection() {
                @Override
                public FrozenCells frozen(WholeDepositSnapshot snapshot, boolean enabled) {
                    return FrozenCells.none();
                }

                @Override
                public boolean protects(ItemStack incoming, boolean enabled) {
                    return false;
                }
            };
            client = new WholeDepositClient(mirrorPlayer, () -> mirrorPlayer.containerMenu,
                    this, protection, this);
            client.open(mirrorMenu);
            nativeFixture.helper.assertTrue(client.idle(), "native sync precedes the initial offer");
        }

        private boolean shift(int sourceSlot, boolean always) {
            LayoutSettings defaults = LayoutSettings.defaults();
            LayoutSettings layout = new LayoutSettings(defaults.families(), defaults.order(), defaults.tags(),
                    defaults.groupTagPrefixes(), defaults.widthPolicy(), defaults.compact(), defaults.itemGroups(),
                    defaults.sortOnOpen(), DepositMode.PERFORMANCE, defaults.sortUnknownMenus());
            return client.shift(sourceSlot, true, new WholeDepositClient.OperationSettings(layout,
                    new DifferentialDepositPolicy.Options(true, always), true), () -> original(sourceSlot));
        }

        private void original(int sourceSlot) {
            originals++;
            mirrorMenu.clicked(sourceSlot, 0, ContainerInput.QUICK_MOVE, mirrorPlayer);
            nativeFixture.menu.clicked(sourceSlot, 0, ContainerInput.QUICK_MOVE, nativeFixture.player);
            nativeFixture.menu.broadcastChanges();
            Runnable next = afterOriginal;
            afterOriginal = null;
            if (next != null) {
                next.run();
            }
        }

        private void deliver(int index) {
            client.replied(replies.get(index));
        }

        private void releaseSync() {
            holdSync = false;
            while (!synchronizedChanges.isEmpty()) {
                synchronizedChanges.removeFirst().run();
            }
        }

        private void releaseOffer() {
            releaseSync();
            Offer offer = heldOffer;
            heldOffer = null;
            holdOffers = false;
            client.offered(offer);
        }

        private void synchronize(Runnable change) {
            if (holdSync) {
                synchronizedChanges.addLast(change);
            } else {
                change.run();
            }
        }

        @Override
        public boolean available() {
            return true;
        }

        @Override
        public void hello(Hello hello) {
            Offer offer = exchange(nativeFixture.helper, Offer.CODEC,
                    nativeFixture.server.hello(exchange(nativeFixture.helper, Hello.CODEC, hello)));
            if (holdOffers || holdSync) {
                heldOffer = offer;
            } else {
                client.offered(offer);
            }
        }

        @Override
        public void submit(Request request) {
            requests.add(request);
            replies.add(nativeFixture.submit(request));
        }

        @Override
        public void local(WholeDepositPlanner.Result result) {
            locals.add(result);
        }

        @Override
        public void completed(Reply reply) {
            completed++;
        }

        @Override
        public void cancelled() {
            cancelled++;
        }

        @Override
        public void sendInitialData(AbstractContainerMenu menu, List<ItemStack> items,
                ItemStack carried, int[] data) {
            nativeFixture.helper.assertTrue(items.size() == mirrorMenu.slots.size() && carried.isEmpty(),
                    "this fixture has a complete grid/inventory and empty cursor");
            List<ItemStack> copies = items.stream().map(ItemStack::copy).toList();
            synchronize(() -> {
                for (int slot = 0; slot < copies.size(); slot++) {
                    mirrorMenu.slots.get(slot).set(copies.get(slot).copy());
                }
            });
        }

        @Override
        public void sendSlotChange(AbstractContainerMenu menu, int slot, ItemStack stack) {
            ItemStack copy = stack.copy();
            synchronize(() -> mirrorMenu.slots.get(slot).set(copy.copy()));
        }

        @Override
        public void sendCarriedChange(AbstractContainerMenu menu, ItemStack carried) {
            nativeFixture.helper.assertTrue(carried.isEmpty(), "quick move never creates cursor cargo");
        }

        @Override
        public void sendDataChange(AbstractContainerMenu menu, int data, int value) {
        }

        @Override
        public RemoteSlot createSlot() {
            return new RemoteSlot.Synchronized(component -> {
                throw new IllegalStateException("Nonpredicted whole-client fixture received a remote hash");
            });
        }
    }

    private static final class Capture implements ContainerSynchronizer {
        private List<ItemStack> items = List.of();
        private boolean failNextChange;

        @Override
        public void sendInitialData(AbstractContainerMenu menu, List<ItemStack> items,
                ItemStack carried, int[] data) {
            this.items = new ArrayList<>();
            for (ItemStack stack : items) {
                this.items.add(stack.copy());
            }
        }

        @Override
        public void sendSlotChange(AbstractContainerMenu menu, int slot, ItemStack stack) {
            if (failNextChange) {
                failNextChange = false;
                throw new IllegalStateException("Test native synchronization failure");
            }
            items.set(slot, stack.copy());
        }

        @Override
        public void sendCarriedChange(AbstractContainerMenu menu, ItemStack carried) {
        }

        @Override
        public void sendDataChange(AbstractContainerMenu menu, int data, int value) {
        }

        @Override
        public RemoteSlot createSlot() {
            return new RemoteSlot.Synchronized(component -> {
                throw new IllegalStateException("Nonpredicted fixture received a remote hash");
            });
        }
    }
}
