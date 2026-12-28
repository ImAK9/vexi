package com.ak.vexi.jei;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.network.chat.Component;
import org.joml.Vector3f;
import sun.misc.Unsafe;

import java.util.ArrayList;
import java.util.List;

/** A mod's menu and screens. A screen can not be made without the game's window, so these are put into the world past their constructors. */
final class Fakes {
    private Fakes() {}

    /** A crafting grid, 0 to 8, a chest beside it, 9 to 17, and what the player carries. */
    static class Bench extends AbstractContainerMenu {
        final SimpleContainer grid = new SimpleContainer(9), chest = new SimpleContainer(9);

        Bench(Inventory inventory) {
            super(null, 1);
            for (int i = 0; i < 9; i++) addSlot(new Slot(grid, i, 0, 0));
            for (int i = 0; i < 9; i++) addSlot(new Slot(chest, i, 0, 0));
            for (int i = 0; i < 36; i++) addSlot(new Slot(inventory, i, 0, 0));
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

    /** Another mod's. */
    static final class OtherBench extends Bench {
        OtherBench(Inventory inventory) {
            super(inventory);
        }
    }

    static final class BenchScreen extends AbstractContainerScreen<Bench> {
        Bench menu;

        private BenchScreen() {
            super(null, null, null);
        }

        @Override
        protected void renderBg(GuiGraphics g, float part, int mx, int my) {}

        @Override
        public Bench getMenu() {
            return menu;
        }

        @Override
        public int getGuiLeft() {
            return 100;
        }

        @Override
        public int getGuiTop() {
            return 50;
        }

        @Override
        public int getXSize() {
            return 176;
        }

        @Override
        public int getYSize() {
            return 166;
        }
    }

    /** A filter's window without slots. */
    static class FilterScreen extends Screen {
        private FilterScreen() {
            super(Component.empty());
        }
    }

    /** Writes down what is filled, where it ends up in the window. */
    static final class Marks extends GuiGraphics {
        private PoseStack pose;
        List<String> all;

        private Marks() {
            super(null, null);
        }

        @Override
        public PoseStack pose() {
            return pose;
        }

        @Override
        public void fill(int x0, int y0, int x1, int y1, int colour) {
            Vector3f a = pose.last().pose().transformPosition(new Vector3f(x0, y0, 0)), b = pose.last().pose().transformPosition(new Vector3f(x1, y1, 0));
            all.add((int) a.x + " " + (int) a.y + " " + (int) b.x + " " + (int) b.y);
        }
    }

    static Marks marks() {
        Marks m = make(Marks.class);
        m.pose = new PoseStack();
        m.all = new ArrayList<>();
        return m;
    }

    static BenchScreen bench(Bench menu) {
        BenchScreen s = make(BenchScreen.class);
        s.menu = menu;
        s.width = 427;
        s.height = 240;
        return s;
    }

    static <T> T make(Class<T> type) {
        try {
            var field = Unsafe.class.getDeclaredField("theUnsafe");
            field.setAccessible(true);
            return type.cast(((Unsafe) field.get(null)).allocateInstance(type));
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }
}
