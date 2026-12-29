package com.ak.vexi.net;

import com.ak.vexi.Viewer;
import com.ak.vexi.loader.Loader;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.inventory.AbstractCraftingMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.level.gamerules.GameRules;
import org.jspecify.annotations.Nullable;

import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Craft one recipe after another in the grid the player has open, from what they carry; no steps: stop. The server lays each out and takes the result with
 * a shift click, as a player would, so tools wear and other mods see it. What does not fit in the inventory is not made.
 */
public record CraftSteps(int menu, List<Step> steps) implements CustomPacketPayload {
    public static final int MOST = 256;
    /** How long all players' crafting may take in one tick. */
    private static final long BUDGET = 10_000_000;

    /** likes: what to take where several things do. */
    public record Step(ResourceKey<Recipe<?>> recipe, int times, List<Holder<Item>> likes) {
        static final StreamCodec<RegistryFriendlyByteBuf, Step> STREAM_CODEC = StreamCodec.composite(
                ResourceKey.streamCodec(Registries.RECIPE), Step::recipe, ByteBufCodecs.VAR_INT, Step::times, ByteBufCodecs.holderRegistry(Registries.ITEM).apply(ByteBufCodecs.list(16)), Step::likes, Step::new);
    }

    public static final Type<CraftSteps> TYPE = new Type<>(Viewer.id("craft_steps"));
    public static final StreamCodec<RegistryFriendlyByteBuf, CraftSteps> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.CONTAINER_ID, CraftSteps::menu, Step.STREAM_CODEC.apply(ByteBufCodecs.list(MOST)), CraftSteps::steps, CraftSteps::new);

    @Override
    public Type<CraftSteps> type() {
        return TYPE;
    }

    /** Only touched on the server's thread. */
    private static final Map<ServerPlayer, Job> JOBS = new LinkedHashMap<>();

    public static void receive(CraftSteps c, ServerPlayer player) {
        Job before = JOBS.remove(player), job = c.job(player);
        if (job != null) JOBS.put(player, job);
        else {
            if (before != null) before.end();
            Crafted.tell(player, false);
        }
    }

    /** After each of the server's ticks. */
    public static void tick() {
        if (JOBS.isEmpty()) return;
        long end = System.nanoTime() + BUDGET;
        JOBS.entrySet().removeIf(e -> {
            Job job = e.getValue();
            try {
                do if (!job.go()) {
                    job.end();
                    Crafted.tell(e.getKey(), job.full);
                    return true;
                } while (System.nanoTime() < end);
                return false;
            } catch (RuntimeException | LinkageError x) {   // another mod's recipe or table
                Viewer.LOG.error("Crafting for {} failed", e.getKey().getScoreboardName(), x);
                Crafted.tell(e.getKey(), false);
                return true;
            }
        });
    }

    public static void stop() {
        JOBS.clear();
    }

    /** What is to be done, or null if there is nothing or the player has no such grid open. */
    public @Nullable Job job(ServerPlayer player) {
        return !steps.isEmpty() && player.containerMenu instanceof AbstractCraftingMenu grid && grid.containerId == menu && !player.isSpectator() && grid.stillValid(player) ? new Job(player, grid, steps) : null;
    }

    public static final class Job {
        private final ServerPlayer player;
        private final AbstractCraftingMenu menu;
        private final List<Step> steps;
        private final Grid grid;
        private int at, done;
        /** Something was not made as it had no room. */
        public boolean full;

        private Job(ServerPlayer player, AbstractCraftingMenu menu, List<Step> steps) {
            this.player = player;
            this.menu = menu;
            this.steps = steps;
            grid = new Grid(menu, player);
        }

        private boolean isOpen() {
            return player.containerMenu == menu && !player.isRemoved() && player.isAlive() && !player.isSpectator() && menu.stillValid(player);
        }

        /** Crafts a stack at most. False if there is nothing left to do. */
        public boolean go() {
            if (!isOpen()) return false;
            while (at < steps.size()) {
                Step s = steps.get(at);
                int now = done < s.times ? craft(s, s.times - done) : 0;
                if (now > 0) {
                    done += now;
                    return true;
                }
                at++;
                done = 0;
            }
            return false;
        }

        /** Gives back what still lies in the grid, a tool, if there is room. */
        public void end() {
            if (!isOpen() || grid.slots.stream().noneMatch(Slot::hasItem)) return;
            List<FillSlots.Put> puts = grid.slots.stream().map(s -> new FillSlots.Put(s.index, ItemStack.EMPTY, 0)).toList();
            if (grid.fits(puts, ItemStack.EMPTY, 0)) new FillSlots(menu.containerId, puts).apply(player);
        }

        /** How often it was made; nothing is moved unless it can be made at least once. */
        private int craft(Step step, int most) {
            var level = player.level();
            var holder = level.recipeAccess().byKey(step.recipe).orElse(null);
            if (holder == null || !FillGrid.fits(menu, holder.value()) || !(holder.value() instanceof CraftingRecipe recipe)) return 0;
            if (level.getGameRules().get(GameRules.LIMITED_CRAFTING) && !player.getRecipeBook().contains(step.recipe)) return 0;
            Grid.Laid laid = grid.lay(recipe, step.likes, Math.min(most, 64), true);
            if (laid == null) return 0;
            ItemStack[] cells = laid.cells();
            int times = laid.times();
            CraftingInput input = CraftingInput.of(menu.getGridWidth(), menu.getGridHeight(), Arrays.stream(cells).map(ItemStack::copy).toList());
            if (!recipe.matches(input, level)) return 0;
            ItemStack result = recipe.assemble(input);
            if (result.isEmpty()) return 0;
            List<FillSlots.Put> puts = grid.puts(cells, times);
            while (!grid.fits(puts, result, times)) {
                if (times == 1) {
                    full = true;
                    return 0;
                }
                puts = grid.puts(cells, times /= 2);
            }
            if (!new FillSlots(menu.containerId, puts).apply(player)) return 0;
            Slot out = menu.getResultSlot();
            if (!ItemStack.isSameItemSameComponents(out.getItem(), result) || out.getItem().getCount() != result.getCount()) return 0;   // another recipe comes first
            menu.clicked(out.index, 0, ContainerInput.QUICK_MOVE, player);
            for (int i = 0; i < cells.length; i++)
                if (!cells[i].isEmpty() && !Grid.stays(cells[i])) return times - (grid.slots.get(i).getItem().is(cells[i].getItem()) ? grid.slots.get(i).getItem().getCount() : 0);
            return 0;
        }
    }

    /** Back to the player: it is over. full: something was not made as the inventory had no room for it. */
    public record Crafted(boolean full) implements CustomPacketPayload {
        public static final Type<Crafted> TYPE = new Type<>(Viewer.id("crafted"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Crafted> STREAM_CODEC = StreamCodec.composite(ByteBufCodecs.BOOL, Crafted::full, Crafted::new);
        /** Set by the client. */
        public static java.util.function.Consumer<Crafted> listener = c -> {};

        private static void tell(ServerPlayer player, boolean full) {
            if (!player.hasDisconnected() && Loader.hears(player, TYPE)) Loader.send(player, new Crafted(full));
        }

        @Override
        public Type<Crafted> type() {
            return TYPE;
        }
    }
}
