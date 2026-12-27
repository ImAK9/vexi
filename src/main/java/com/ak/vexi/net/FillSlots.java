package com.ak.vexi.net;

import com.ak.vexi.Viewer;
import com.ak.vexi.api.Ask;
import com.ak.vexi.api.Page;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ResultContainer;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * The + in another mod's machine, sent to the server: what should lie in which slot of the open menu afterwards. What lies there now goes back to the player.
 * The server believes nothing of it: every slot must let the player take and place as a click would, and all of it must be there.
 */
public record FillSlots(int menu, List<Put> puts) implements CustomPacketPayload {
    private static final int MOST = 128;

    /** what: exactly this, so many times; empty for a slot that is only cleared. */
    public record Put(int slot, ItemStack what, int count) {
        static final StreamCodec<RegistryFriendlyByteBuf, Put> STREAM_CODEC = StreamCodec.composite(
                ByteBufCodecs.VAR_INT, Put::slot, ItemStack.OPTIONAL_STREAM_CODEC, Put::what, ByteBufCodecs.VAR_INT, Put::count, Put::new);
    }

    public static final Type<FillSlots> TYPE = new Type<>(Viewer.id("fill_slots"));
    public static final StreamCodec<RegistryFriendlyByteBuf, FillSlots> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.CONTAINER_ID, FillSlots::menu, Put.STREAM_CODEC.apply(ByteBufCodecs.list(MOST)), FillSlots::puts, FillSlots::new);

    @Override
    public Type<FillSlots> type() {
        return TYPE;
    }

    /** Stacks that are the same, counted together. */
    private static final class Pile {
        final ItemStack stack;
        int count;

        Pile(ItemStack stack) {
            this.stack = stack;
        }
    }

    private static void add(List<Pile> piles, ItemStack stack) {
        if (stack.isEmpty()) return;
        for (Pile p : piles) if (ItemStack.isSameItemSameComponents(p.stack, stack)) {
            p.count += stack.getCount();
            return;
        }
        Pile p = new Pile(stack.copyWithCount(1));
        p.count = stack.getCount();
        piles.add(p);
    }

    /** What there is to lay out: what the player carries, and what lies in these slots. */
    private static List<Pile> piles(AbstractContainerMenu menu, Player player, Iterable<Integer> slots) {
        List<Pile> piles = new ArrayList<>();
        for (ItemStack s : player.getInventory().getNonEquipmentItems()) add(piles, s);
        for (int i : slots) add(piles, menu.getSlot(i).getItem());
        return piles;
    }

    private static boolean open(AbstractContainerMenu menu, Player player, int slot) {
        if (slot < 0 || slot >= menu.slots.size()) return false;
        Slot s = menu.getSlot(slot);
        return !(s.container instanceof Inventory) && !(s.container instanceof ResultContainer) && !s.isFake() && (!s.hasItem() || s.mayPickup(player));
    }

    /** What the page's slots hold that goes in, in order: the empty ones too, but no liquids. */
    private static List<com.ak.vexi.api.Slot> goingIn(Page page) {
        return page.slots().stream().filter(s -> (s.role() == com.ak.vexi.api.Slot.Role.IN || s.role() == com.ak.vexi.api.Slot.Role.KEPT) && s.fluid().isEmpty() && s.stuff() == null).toList();
    }

    /** Whether the page can lie in these slots at all. */
    public static boolean fits(AbstractContainerMenu menu, Player player, int[] slots, Page page) {
        List<com.ak.vexi.api.Slot> in = goingIn(page);
        for (int i = slots.length; i < in.size(); i++) if (!in.get(i).isEmpty()) return false;
        for (int s : slots) if (!open(menu, player, s)) return false;
        return in.stream().anyMatch(s -> !s.isEmpty());
    }

    /** What to lay where to make it so many times at once, or null if something is missing or a slot does not hold so many. */
    public static @Nullable List<Put> plan(AbstractContainerMenu menu, Player player, int[] slots, Page page, int times) {
        if (!fits(menu, player, slots, page)) return null;
        List<Pile> piles = piles(menu, player, java.util.Arrays.stream(slots).boxed().toList());
        List<com.ak.vexi.api.Slot> in = goingIn(page);
        Put[] puts = new Put[slots.length];
        for (int i = 0; i < slots.length; i++) puts[i] = new Put(slots[i], ItemStack.EMPTY, 0);
        List<Integer> order = new ArrayList<>();
        for (int i = 0; i < Math.min(slots.length, in.size()); i++) if (!in.get(i).isEmpty()) order.add(i);
        order.sort(Comparator.comparingInt(i -> in.get(i).items().size()));   // what only one thing does for comes first
        for (int i : order) {
            com.ak.vexi.api.Slot want = in.get(i);
            Slot to = menu.getSlot(slots[i]);
            Pile best = null;
            int need = 0;
            for (ItemStack choice : want.items()) {
                int n = want.role() == com.ak.vexi.api.Slot.Role.KEPT ? choice.getCount() : choice.getCount() * times;
                Ask ask = new Ask(choice.copyWithCount(1), net.minecraft.world.level.material.Fluids.EMPTY);
                for (Pile p : piles)
                    if (p.count >= n && (best == null || p.count > best.count) && ask.is(p.stack) && to.mayPlace(p.stack) && n <= Math.min(p.stack.getMaxStackSize(), to.getMaxStackSize(p.stack))) {
                        best = p;
                        need = n;
                    }
            }
            if (best == null) return null;
            best.count -= need;
            puts[i] = new Put(slots[i], best.stack, need);
        }
        return List.of(puts);
    }

    /** How often it can be laid out at once. */
    public static int most(AbstractContainerMenu menu, Player player, int[] slots, Page page) {
        int can = 0, not = 65;
        while (not - can > 1) {
            int mid = (can + not) / 2;
            if (plan(menu, player, slots, page, mid) != null) can = mid;
            else not = mid;
        }
        return can;
    }

    public static void receive(FillSlots f, IPayloadContext context) {
        if (context.player() instanceof ServerPlayer player) f.apply(player);
    }

    /** False if nothing was done: another screen by now, a slot that is not the player's to use, or something is not there. */
    public boolean apply(ServerPlayer player) {
        AbstractContainerMenu open = player.containerMenu;
        if (player.isSpectator() || open.containerId != menu || !open.stillValid(player)) return false;
        Set<Integer> slots = new HashSet<>();
        for (Put p : puts) {
            if (!slots.add(p.slot) || !open(open, player, p.slot) || p.count < 0 || p.count > 0 && p.what.isEmpty()) return false;
            if (p.count > 0 && (!open.getSlot(p.slot).mayPlace(p.what) || p.count > Math.min(p.what.getMaxStackSize(), open.getSlot(p.slot).getMaxStackSize(p.what)))) return false;
        }
        List<Pile> there = piles(open, player, slots);
        for (Put p : puts) {
            if (p.count == 0) continue;
            Pile from = there.stream().filter(t -> ItemStack.isSameItemSameComponents(t.stack, p.what)).findFirst().orElse(null);
            if (from == null || from.count < p.count) return false;
            from.count -= p.count;
        }
        player.resetLastActionTime();
        List<ItemStack> loose = new ArrayList<>();   // taken out of the slots, not laid down again yet
        for (Put p : puts) {
            Slot s = open.getSlot(p.slot);
            if (s.hasItem()) loose.add(s.safeTake(s.getItem().getCount(), Integer.MAX_VALUE, player));
        }
        for (Put p : puts) {
            if (p.count == 0) continue;
            ItemStack rest = open.getSlot(p.slot).safeInsert(take(player.getInventory(), loose, p));
            if (!rest.isEmpty()) loose.add(rest);
        }
        for (ItemStack s : loose) if (!s.isEmpty()) player.getInventory().placeItemBackInInventory(s);
        open.broadcastChanges();
        return true;
    }

    private static ItemStack take(Inventory inventory, List<ItemStack> loose, Put p) {
        int need = p.count;
        for (ItemStack s : loose) if (need > 0 && ItemStack.isSameItemSameComponents(s, p.what)) {
            int n = Math.min(need, s.getCount());
            s.shrink(n);
            need -= n;
        }
        List<ItemStack> carried = inventory.getNonEquipmentItems();
        for (int i = 0; i < carried.size() && need > 0; i++) if (ItemStack.isSameItemSameComponents(carried.get(i), p.what)) need -= inventory.removeItem(i, need).getCount();
        return p.what.copyWithCount(p.count - need);
    }
}
