package io.github.eykettle.bentosort.gametest;

import io.github.eykettle.bentosort.click.Click;
import io.github.eykettle.bentosort.click.ClickButton;
import io.github.eykettle.bentosort.click.ClickPlanner;
import io.github.eykettle.bentosort.click.ClickPace;
import io.github.eykettle.bentosort.click.ClickRules;
import io.github.eykettle.bentosort.click.ClickStep;
import io.github.eykettle.bentosort.click.ClickTrace;
import io.github.eykettle.bentosort.click.CursorInventory;
import io.github.eykettle.bentosort.click.GameClicks;
import io.github.eykettle.bentosort.family.StackKey;
import io.github.eykettle.bentosort.plan.SlotTarget;
import io.github.eykettle.bentosort.plan.FrozenCells;
import io.github.eykettle.bentosort.plan.LayoutSettings;
import io.github.eykettle.bentosort.plan.SortRequest;
import io.github.eykettle.bentosort.plan.SortRun;
import io.github.eykettle.bentosort.plan.SortTrigger;
import io.github.eykettle.bentosort.slots.OwnedSlot;
import io.github.eykettle.bentosort.slots.SortableArea;
import io.github.eykettle.bentosort.plan.SlotTarget.SlotState;
import io.github.eykettle.bentosort.stacks.GameStacks;
import java.util.HashMap;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.level.GameType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemStackTemplate;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.BundleContents;

/** Real server-side PICKUP replay; no GUI or network acknowledgement is claimed. */
public final class BundleExchangeTests {
    private static final ClickRules RULES =
            new ClickRules(GameStacks::maxStackSize, GameStacks::isBundle);

    private static ItemStack bag(String name, ItemStack cargo) {
        ItemStack bag = new ItemStack(Items.BUNDLE, 1);
        bag.set(DataComponents.CUSTOM_NAME, Component.literal(name));
        bag.set(DataComponents.BUNDLE_CONTENTS,
                new BundleContents(List.of(ItemStackTemplate.fromNonEmptyStack(cargo))));
        return bag;
    }

    private static Map<StackKey, Integer> quantities(Stream<ItemStack> stacks) {
        Map<StackKey, Integer> totals = new HashMap<>();
        stacks.filter(stack -> !stack.isEmpty()).forEach(stack ->
                totals.merge(GameStacks.keyOf(stack), stack.getCount(), Integer::sum));
        return totals;
    }

    private static Map<String, Map<StackKey, Integer>> bagCargo(Grid menu) {
        Map<String, Map<StackKey, Integer>> cargo = new HashMap<>();
        Stream.concat(menu.slots.stream().map(Slot::getItem), Stream.of(menu.getCarried()))
                .filter(stack -> !stack.isEmpty() && GameStacks.isBundle(GameStacks.keyOf(stack)))
                .forEach(stack -> cargo.put(stack.get(DataComponents.CUSTOM_NAME).getString(),
                        quantities(stack.get(DataComponents.BUNDLE_CONTENTS).itemCopies())));
        return cargo;
    }

    private static void replay(GameTestHelper helper, List<ItemStack> before,
            List<ItemStack> goal) {
        Player player = helper.makeMockServerPlayer(GameType.SURVIVAL);
        Grid menu = new Grid(before);
        player.containerMenu = menu;
        List<SlotState> cells = before.stream().map(GameClicks::stateOf).toList();
        SlotTarget target = SlotTarget.of(before.size(), goal.stream().map(GameClicks::stateOf).toList());
        CursorInventory current = CursorInventory.holding(cells, RULES);
        List<Click> clicks = new ClickPlanner(GameStacks::maxStackSize).plan(current, target);
        helper.assertFalse(clicks.isEmpty(), "the exchange must have a plan");
        boolean secondary = before.stream().filter(stack -> !stack.isEmpty())
                .anyMatch(stack -> GameStacks.isBundle(GameStacks.keyOf(stack)));
        helper.assertValueEqual(secondary,
                clicks.stream().anyMatch(click -> click.button() == ClickButton.RIGHT),
                "only a bundle exchange introduces a secondary action");
        Map<StackKey, Integer> outer = quantities(before.stream());
        Map<String, Map<StackKey, Integer>> contents = bagCargo(menu);
        for (ClickStep step : ClickTrace.of(current, clicks)) {
            Slot slot = menu.getSlot(step.click().cell());
            helper.assertTrue(GameClicks.maySend(step, slot, menu.getCarried(), player),
                    "the live click must pass its precondition");
            menu.clicked(slot.index, step.click().button() == ClickButton.LEFT ? 0 : 1,
                    ContainerInput.PICKUP, player);
            helper.assertTrue(GameClicks.matchesAfter(step, slot, menu.getCarried()),
                    "native slot/cursor result differs from the model");
            helper.assertValueEqual(outer, quantities(Stream.concat(
                    menu.slots.stream().map(Slot::getItem), Stream.of(menu.getCarried()))),
                    "outer cargo");
            helper.assertValueEqual(contents, bagCargo(menu), "each bundle's cargo");
        }
        helper.assertTrue(menu.getCarried().isEmpty(), "the completed cursor must be empty");
        helper.assertValueEqual(target.cells(), menu.slots.stream()
                .map(slot -> GameClicks.stateOf(slot.getItem())).toList(), "layout target");
        helper.succeed();
    }

    @GameTest
    public void bundleOnCursor(GameTestHelper helper) {
        ItemStack bag = bag("one", new ItemStack(Items.IRON_INGOT, 3));
        ItemStack dirt = new ItemStack(Items.DIRT, 16);
        replay(helper, List.of(bag, dirt), List.of(dirt.copy(), bag.copy()));
    }

    @GameTest
    public void bundleInTarget(GameTestHelper helper) {
        ItemStack bag = bag("one", new ItemStack(Items.GOLD_INGOT, 5));
        ItemStack dirt = new ItemStack(Items.DIRT, 16);
        replay(helper, List.of(dirt, bag), List.of(bag.copy(), dirt.copy()));
    }

    @GameTest
    public void twoDifferentBundles(GameTestHelper helper) {
        ItemStack first = bag("one", new ItemStack(Items.IRON_INGOT, 3));
        ItemStack second = bag("two", new ItemStack(Items.GOLD_INGOT, 5));
        replay(helper, List.of(first, second), List.of(second.copy(), first.copy()));
    }

    @GameTest
    public void exchangeThenPlaceIntoEmptySlot(GameTestHelper helper) {
        ItemStack bag = bag("one", new ItemStack(Items.IRON_INGOT, 3));
        ItemStack dirt = new ItemStack(Items.DIRT, 16);
        replay(helper, List.of(bag, dirt, ItemStack.EMPTY),
                List.of(ItemStack.EMPTY, bag.copy(), dirt.copy()));
    }

    @GameTest
    public void shulkerExchangeRemainsOrdinary(GameTestHelper helper) {
        ItemStack box = new ItemStack(Items.SHULKER_BOX, 1);
        ItemStack dirt = new ItemStack(Items.DIRT, 16);
        replay(helper, List.of(box, dirt), List.of(dirt.copy(), box.copy()));
    }

    private static void assertStep(GameTestHelper helper, Grid menu, Player player, ClickStep step,
            Map<StackKey, Integer> outer, Map<String, Map<StackKey, Integer>> contents) {
        Slot slot = menu.getSlot(step.click().cell());
        helper.assertTrue(GameClicks.maySend(step, slot, menu.getCarried(), player), "legal step");
        menu.clicked(slot.index, step.click().button() == ClickButton.LEFT ? 0 : 1,
                ContainerInput.PICKUP, player);
        helper.assertTrue(GameClicks.matchesAfter(step, slot, menu.getCarried()), "step result");
        helper.assertValueEqual(outer, quantities(Stream.concat(menu.slots.stream().map(Slot::getItem),
                Stream.of(menu.getCarried()))), "outer cargo");
        helper.assertValueEqual(contents, bagCargo(menu), "bundle cargo");
    }

    private static void runSort(GameTestHelper helper, SortTrigger trigger, boolean strip,
            boolean pinned) {
        ItemStack bundle = bag("one", new ItemStack(Items.IRON_INGOT, 3));
        SlotState expectedBundle = GameClicks.stateOf(bundle);
        ItemStack apple = new ItemStack(Items.APPLE, 1);
        ItemStack dirt = new ItemStack(Items.DIRT, 16);
        List<ItemStack> initial = new ArrayList<>(Collections.nCopies(9, ItemStack.EMPTY));
        initial.set(0, bundle);
        initial.set(strip ? 1 : 3, dirt);
        initial.set(strip ? 2 : 6, apple);
        Grid menu = new Grid(initial, 3);
        Player player = helper.makeMockServerPlayer(GameType.SURVIVAL);
        player.containerMenu = menu;
        List<OwnedSlot> owned = menu.slots.stream().map(slot -> new OwnedSlot(slot.index,
                slot.x, slot.y, 0, slot.getContainerSlot(), true)).toList();
        SortableArea area = SortableArea.of(owned, 0, -1).orElseThrow();
        SortRequest request = switch (trigger) {
            case PRESS -> SortRequest.press(area, 0, !strip);
            case OPEN -> SortRequest.onOpen(area);
            case TRANSFER -> SortRequest.afterTransfer(area);
        };
        FrozenCells frozen = pinned ? FrozenCells.at(List.of(0)) : FrozenCells.none();
        SortRun.Start start = SortRun.press(request, initial.stream().map(GameClicks::stateOf).toList(),
                LayoutSettings.defaults(), RULES, 7, false, ClickPace.INSTANT, frozen);
        helper.assertTrue(start instanceof SortRun.Start.Started, "the fixture needs a moving run");
        SortRun run = ((SortRun.Start.Started) start).run();
        Map<StackKey, Integer> outer = quantities(initial.stream());
        var contents = bagCargo(menu);
        boolean finished = false;
        boolean right = false;
        for (int limit = 0; limit < 100; limit++) {
            var outcome = run.step(7, true, true);
            if (outcome instanceof SortRun.Outcome.Send send) {
                helper.assertTrue(!pinned || send.click().cell() != 0, "pinned slot is not clicked");
                helper.assertTrue(!strip || send.click().cell() < 3, "strip does not escape");
                right |= send.click().button() == ClickButton.RIGHT;
                assertStep(helper, menu, player, send.step(), outer, contents);
            } else {
                helper.assertTrue(outcome instanceof SortRun.Outcome.Finished, "the run must finish");
                finished = true;
                break;
            }
        }
        helper.assertTrue(finished, "a run cannot be truncated by the fixture limit");
        helper.assertTrue(menu.getCarried().isEmpty(), "completed cursor");
        helper.assertValueEqual(!pinned, right, "unprotected bundle actually exchanges");
        helper.assertValueEqual(GameClicks.stateOf(
                menu.getSlot(pinned ? 0 : strip ? 1 : 3).getItem()), expectedBundle, "bundle position");
    }

    @GameTest
    public void wholePressOpenAndFollowUpUseSafeExchange(GameTestHelper helper) {
        for (SortTrigger trigger : SortTrigger.values()) {
            runSort(helper, trigger, false, false);
        }
        helper.succeed();
    }

    @GameTest
    public void stripUsesSafeExchangeWithoutEscaping(GameTestHelper helper) {
        runSort(helper, SortTrigger.PRESS, true, false);
        helper.succeed();
    }

    @GameTest
    public void pinnedBundlesStayOutOfWholeAndStripWalks(GameTestHelper helper) {
        runSort(helper, SortTrigger.PRESS, false, true);
        runSort(helper, SortTrigger.PRESS, true, true);
        helper.succeed();
    }

    @GameTest
    public void disallowedAndStaleExchangesAreNotSent(GameTestHelper helper) {
        ItemStack bundle = bag("one", new ItemStack(Items.IRON_INGOT, 3));
        ItemStack dirt = new ItemStack(Items.DIRT, 16);
        for (int refusal = 0; refusal < 5; refusal++) {
            final int kind = refusal;
            Grid menu = new Grid(List.of(bundle.copy(), dirt.copy()), 2) {
                @Override
                protected Slot addSlot(Slot slot) {
                    if (slot.getContainerSlot() != 1) {
                        return super.addSlot(slot);
                    }
                    return super.addSlot(new Slot(slot.container, slot.getContainerSlot(), slot.x, slot.y) {
                        @Override
                        public boolean mayPlace(ItemStack stack) {
                            return kind != 0;
                        }
                        @Override
                        public boolean mayPickup(Player player) {
                            return kind != 1;
                        }
                        @Override
                        public int getMaxStackSize(ItemStack stack) {
                            return kind == 3 ? 0 : super.getMaxStackSize(stack);
                        }
                        @Override
                        public boolean isActive() {
                            return kind != 4;
                        }
                    });
                }
            };
            Player player = helper.makeMockServerPlayer(GameType.SURVIVAL);
            var current = CursorInventory.holding(menu.slots.stream()
                    .map(slot -> GameClicks.stateOf(slot.getItem())).toList(), RULES);
            var target = SlotTarget.of(2, List.of(GameClicks.stateOf(dirt), GameClicks.stateOf(bundle)));
            var steps = ClickTrace.of(current, new ClickPlanner(GameStacks::maxStackSize).plan(current, target));
            ClickStep pickup = steps.getFirst();
            helper.assertTrue(GameClicks.maySend(pickup, menu.getSlot(0), menu.getCarried(), player), "pickup");
            menu.clicked(0, 0, ContainerInput.PICKUP, player);
            if (kind == 2) {
                menu.getSlot(1).set(new ItemStack(Items.COAL, 1));
            }
            var beforeSlot = GameClicks.stateOf(menu.getSlot(1).getItem());
            var beforeCursor = GameClicks.stateOf(menu.getCarried());
            helper.assertFalse(GameClicks.maySend(steps.get(1), menu.getSlot(1), menu.getCarried(), player),
                    "denied or changed target must not dispatch");
            helper.assertValueEqual(beforeSlot, GameClicks.stateOf(menu.getSlot(1).getItem()), "slot unchanged");
            helper.assertValueEqual(beforeCursor, GameClicks.stateOf(menu.getCarried()), "cursor unchanged");
        }
        helper.succeed();
    }

    @GameTest
    public void thePrimaryStorageGestureIsRejectedBeforeDispatch(GameTestHelper helper) {
        ItemStack bundle = bag("one", new ItemStack(Items.IRON_INGOT, 3));
        ItemStack dirt = new ItemStack(Items.DIRT, 16);
        Grid menu = new Grid(List.of(bundle, dirt));
        Player player = helper.makeMockServerPlayer(GameType.SURVIVAL);
        player.containerMenu = menu;
        var initial = CursorInventory.holding(menu.slots.stream()
                .map(slot -> GameClicks.stateOf(slot.getItem())).toList(), RULES);
        var target = SlotTarget.of(2, List.of(GameClicks.stateOf(dirt), GameClicks.stateOf(bundle)));
        var steps = ClickTrace.of(initial, new ClickPlanner(GameStacks::maxStackSize).plan(initial, target));
        menu.clicked(0, 0, ContainerInput.PICKUP, player);
        ClickStep swap = steps.get(1);
        ClickStep primary = new ClickStep(Click.left(1), swap.slotBefore(), swap.cursorBefore(),
                swap.slotAfter(), swap.cursorAfter());
        helper.assertFalse(GameClicks.maySend(primary, menu.getSlot(1), menu.getCarried(), player),
                "primary bundle storage is not a safe exchange");
        helper.assertTrue(GameClicks.maySend(swap, menu.getSlot(1), menu.getCarried(), player),
                "the secondary exchange is permitted");
        // A negative control in this isolated fixture proves the old action changes cargo.
        menu.clicked(1, 0, ContainerInput.PICKUP, player);
        helper.assertFalse(GameClicks.matchesAfter(swap, menu.getSlot(1), menu.getCarried()),
                "the legacy primary action does not reach the exchange state");
        helper.assertValueEqual(2, menu.getCarried().get(DataComponents.BUNDLE_CONTENTS).size(),
                "the old action inserts dirt alongside iron");
        helper.succeed();
    }

    @GameTest
    public void closingOrChangingMenuCancelsBeforeNextClick(GameTestHelper helper) {
        ItemStack bundle = bag("one", new ItemStack(Items.IRON_INGOT, 3));
        List<ItemStack> initial = new ArrayList<>(Collections.nCopies(9, ItemStack.EMPTY));
        initial.set(0, bundle);
        initial.set(3, new ItemStack(Items.DIRT, 16));
        initial.set(6, new ItemStack(Items.APPLE, 1));
        for (boolean closed : List.of(false, true)) {
            Grid menu = new Grid(initial.stream().map(ItemStack::copy).toList(), 3);
            var owned = menu.slots.stream().map(slot -> new OwnedSlot(slot.index, slot.x, slot.y,
                    0, slot.getContainerSlot(), true)).toList();
            var area = SortableArea.of(owned, 0, -1).orElseThrow();
            var start = SortRun.press(SortRequest.press(area, -1, true), menu.slots.stream()
                    .map(slot -> GameClicks.stateOf(slot.getItem())).toList(), LayoutSettings.defaults(),
                    RULES, 7, false, ClickPace.PACED, FrozenCells.none());
            SortRun run = ((SortRun.Start.Started) start).run();
            var first = (SortRun.Outcome.Send) run.step(7, true, true);
            Player player = helper.makeMockServerPlayer(GameType.SURVIVAL);
            menu.clicked(first.click().cell(), 0, ContainerInput.PICKUP, player);
            var cursor = GameClicks.stateOf(menu.getCarried());
            helper.assertTrue(run.step(closed ? 7 : 8, !closed, false) instanceof SortRun.Outcome.Notice,
                    "lifetime failure cancels even without a send budget");
            helper.assertValueEqual(cursor, GameClicks.stateOf(menu.getCarried()), "no extra click");
        }
        helper.succeed();
    }

    private static class Grid extends AbstractContainerMenu {
        Grid(List<ItemStack> contents) {
            this(contents, contents.size());
        }

        Grid(List<ItemStack> contents, int width) {
            super(null, 7);
            SimpleContainer container = new SimpleContainer(contents.size());
            for (int cell = 0; cell < contents.size(); cell++) {
                container.setItem(cell, contents.get(cell));
                addSlot(new Slot(container, cell, cell % width * 18, cell / width * 18));
            }
        }

        @Override
        public ItemStack quickMoveStack(Player player, int slot) {
            return ItemStack.EMPTY;
        }

        @Override
        public boolean stillValid(Player player) {
            return true;
        }
    }
}
