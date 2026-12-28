package com.ak.vexi.client;

import com.ak.vexi.book.Places;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Options;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.client.input.InputWithModifiers;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.util.FormattedCharSequence;
import net.neoforged.neoforge.client.settings.IKeyConflictContext;
import net.neoforged.neoforge.client.settings.KeyConflictContext;
import net.neoforged.neoforge.client.settings.KeyModifier;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.IntConsumer;
import java.util.function.Supplier;

/** What a player can set, in five tabs, one line each. What the line under the mouse does stands below them. Every click counts at once. */
final class SettingsScreen extends Screen {
    private static final int LINE = 18, HEAD = 31, FOOT = 50, MOST = 8;
    private static final int CHOSEN = 0xFFE3E3E3, RED = 0xFFA02020;

    private enum Tab { LAYOUT, LIST, RECIPES, TREES, KEYS }

    /** step: 1 for the next choice, -1 for the one before. number: it is one, with a < and a >. */
    private record Row(Component name, Component tip, Supplier<Component> says, IntConsumer step, boolean number, Runnable reset) {}

    /** The tab that was open last. */
    private static Tab tab = Tab.LAYOUT;

    private final @Nullable Screen parent;
    private final Saved saved = ViewerClient.OVERLAY.saved(), usual = Saved.usual();
    private final List<Row> rows = new ArrayList<>();
    private final List<KeyMapping> keys = List.of(ViewerClient.RECIPES, ViewerClient.USES, ViewerClient.TREE, ViewerClient.FAVOURITE, ViewerClient.SEARCH, ViewerClient.TOGGLE, ViewerClient.CHEAT, ViewerClient.PIN);
    private int left, top, wide, high, button;
    /** The key that waits for a new one. */
    private @Nullable KeyMapping waits;

    SettingsScreen(@Nullable Screen parent) {
        super(Component.translatable("vexi.settings"));
        this.parent = parent;
    }

    private static Component word(String key) {
        return Component.translatable("vexi.settings." + key);
    }

    private void either(String key, String yes, String no, BooleanSupplier is, Consumer<Boolean> set, boolean usual) {
        rows.add(new Row(word(key), tip(key), () -> word(is.getAsBoolean() ? yes : no), by -> set.accept(!is.getAsBoolean()), false, () -> set.accept(usual)));
    }

    private void number(String key, int from, int to, Supplier<Integer> is, Consumer<Integer> set, int usual) {
        rows.add(new Row(word(key), tip(key), () -> Component.literal(String.valueOf(is.get())), by -> set.accept(from + Math.floorMod(is.get() + by - from, to - from + 1)), true, () -> set.accept(usual)));
    }

    /** A few words about a line, none where its name says it all. */
    private static Component tip(String key) {
        return net.minecraft.locale.Language.getInstance().has("vexi.settings." + key + ".tip") ? word(key + ".tip") : Component.empty();
    }

    /** One of several, each with a word: key.0 and so on. */
    private void choice(String key, int from, int to, Supplier<Integer> is, Consumer<Integer> set, int usual) {
        rows.add(new Row(word(key), tip(key), () -> word(key + "." + is.get()), by -> set.accept(from + Math.floorMod(is.get() + by - from, to - from + 1)), false, () -> set.accept(usual)));
    }

    /** The lines of a tab. */
    private void rows(Tab of) {
        rows.clear();
        switch (of) {
            case LAYOUT -> {
                either("list", "shown", "hidden", () -> saved.shown, v -> saved.shown = v, usual.shown);
                either("list_side", "left", "right", () -> saved.listLeft, v -> saved.listLeft = v, usual.listLeft);
                number("columns", Places.FEWEST, Places.MOST_COLUMNS, () -> saved.columns, v -> saved.columns = v, usual.columns);
                choice("height", 2, 4, () -> saved.part, v -> saved.part = v, usual.part);
                choice("search_bar", 0, 2, () -> saved.searchBar, v -> saved.searchBar = v, usual.searchBar);
                either("buttons", "shown", "hidden", () -> saved.buttons, v -> saved.buttons = v, usual.buttons);
                either("favourites", "shown", "hidden", () -> saved.showFavourites, v -> saved.showFavourites = v, usual.showFavourites);
                number("favourite_columns", 1, 9, () -> saved.favouriteColumns, v -> saved.favouriteColumns = v, usual.favouriteColumns);
            }
            case LIST -> {
                either("alike", "together", "apart", () -> saved.alike, v -> saved.alike = v, usual.alike);
                either("search", "kept", "cleared", () -> saved.keepSearch, v -> saved.keepSearch = v, usual.keepSearch);
                either("cheat", "on", "off", () -> saved.cheat, v -> saved.cheat = v, usual.cheat);
                either("mod_names", "shown", "hidden", () -> saved.modNames, v -> saved.modNames = v, usual.modNames);
                either("hints", "shown", "hidden", () -> saved.hints, v -> saved.hints = v, usual.hints);
                either("recent", "shown", "hidden", () -> saved.showRecent, v -> saved.showRecent = v, usual.showRecent);
                if (ViewerClient.OVERLAY.canHide(parent)) for (boolean group : new boolean[]{true, false}) {
                    String key = group ? "own_groups" : "hide";
                    rows.add(new Row(word(key), tip(key), () -> word("pick"), by -> {
                        onClose();
                        ViewerClient.OVERLAY.pick(group);
                    }, false, () -> {}));   // the usual settings bring nothing back
                }
            }
            case RECIPES -> {
                either("size", "as_needed", "always_large", () -> !saved.large, v -> saved.large = !v, !usual.large);
                either("places", "shown", "hidden", () -> saved.places, v -> saved.places = v, usual.places);
                either("tags", "shown", "hidden", () -> saved.tags, v -> saved.tags = v, usual.tags);
                either("power", "shown", "hidden", () -> saved.power, v -> saved.power = v, usual.power);
                either("arrows", "moving", "still", () -> saved.arrows, v -> saved.arrows = v, usual.arrows);
                either("tree_button", "shown", "hidden", () -> saved.treeButton, v -> saved.treeButton = v, usual.treeButton);
                either("ids", "shown", "hidden", () -> saved.ids, v -> saved.ids = v, usual.ids);
            }
            case TREES -> {
                boolean world = minecraft.level != null;   // these two are kept with the trees, which are read with a world
                if (world) either("chests", "counted", "not_counted", () -> MyTrees.trees.chests, v -> MyTrees.trees.chests = v, true);
                either("large_trees", "first_row", "whole", () -> !saved.wholeTrees, v -> saved.wholeTrees = !v, !usual.wholeTrees);
                if (world) either("pin", "right", "left", () -> MyTrees.trees.pinRight, v -> MyTrees.trees.pinRight = v, false);
                number("pin_lines", 1, 12, () -> saved.pinLines, v -> saved.pinLines = v, usual.pinLines);
                either("pin_next", "shown", "hidden", () -> saved.pinNext, v -> saved.pinNext = v, usual.pinNext);
                choice("pin_back", 0, 2, () -> saved.pinBack, v -> saved.pinBack = v, usual.pinBack);
            }
            case KEYS -> {
                for (KeyMapping k : keys) rows.add(new Row(Component.translatable(k.getName()), word("key.tip"), () -> k == waits ? word("press") : k.getTranslatedKeyMessage(), by -> waits = k == waits ? null : k, false, () -> {
                    k.setToDefault();
                    KeyMapping.resetMapping();
                }));
            }
        }
    }

    @Override
    protected void init() {
        int names = 0;
        button = 60;
        for (Tab t : Tab.values()) {   // one size for all tabs
            rows(t);
            for (Row r : rows) names = Math.max(names, font.width(r.name));
        }
        for (String s : List.of("shown", "hidden", "together", "apart", "kept", "cleared", "on", "off", "as_needed", "always_large", "moving", "still", "counted", "not_counted", "first_row", "whole", "right", "left", "press", "pick", "pin_back.0", "pin_back.1", "pin_back.2", "height.2", "height.3", "height.4", "search_bar.0", "search_bar.1", "search_bar.2"))
            button = Math.max(button, font.width(word(s)) + 12);
        for (KeyMapping k : keys) button = Math.max(button, font.width(k.getTranslatedKeyMessage()) + 12);
        int heads = 14;
        for (Tab t : Tab.values()) heads += font.width(name(t)) + 17;
        wide = Math.min(width - 8, Math.max(Math.max(heads, 240), names + button + 34));
        button = Math.min(button, Math.max(60, wide - 34 - names));
        high = HEAD + MOST * LINE + FOOT;
        left = (width - wide) / 2;
        top = Math.max(2, (height - high) / 2);
        rows(tab);

        int x = left + 10;
        for (Tab t : Tab.values()) {
            int w = font.width(name(t)) + 14;
            addRenderableWidget(new Choice(x, top + 8, w, name(t), () -> name(t), false, () -> t == tab, by -> {
                tab = t;
                waits = null;
                rebuildWidgets();
            }));
            x += w + 3;
        }
        for (int i = 0; i < rows.size(); i++) {
            Row r = rows.get(i);
            addRenderableWidget(new Choice(left + wide - 10 - button, top + HEAD + i * LINE, button, r.name, r.says, r.number, null, by -> {
                r.step.accept(by);
                keep();
            }));
        }
        Component back = word("defaults");
        int y = top + high - 22, done = font.width(CommonComponents.GUI_DONE) + 20;
        addRenderableWidget(new Choice(left + 10, y, font.width(back) + 20, back, () -> back, false, null, by -> {
            waits = null;
            rows.forEach(r -> r.reset.run());
            keep();
        }));
        addRenderableWidget(new Choice(left + wide - 10 - done, y, done, CommonComponents.GUI_DONE, () -> CommonComponents.GUI_DONE, false, null, by -> onClose()));
    }

    private static Component name(Tab t) {
        return word("tab." + t.name().toLowerCase(java.util.Locale.ROOT));
    }

    private void keep() {
        if (tab == Tab.KEYS) minecraft.options.save();
        else {
            saved.changed();
            if (minecraft.level != null) MyTrees.save();
        }
    }

    // ---- a new key ----

    private void take(KeyModifier with, InputConstants.Key key) {
        waits.setKeyModifierAndCode(with, key);
        KeyMapping.resetMapping();
        waits = null;
        keep();
    }

    @Override
    public boolean keyPressed(KeyEvent e) {
        if (waits == null) return super.keyPressed(e);
        InputConstants.Key key = InputConstants.getKey(e);
        if (e.isEscape()) take(KeyModifier.NONE, InputConstants.UNKNOWN);
        else if (!KeyModifier.isKeyCodeModifier(key)) take((e.modifiers() & 2) != 0 ? KeyModifier.CONTROL : (e.modifiers() & 1) != 0 ? KeyModifier.SHIFT : (e.modifiers() & 4) != 0 ? KeyModifier.ALT : KeyModifier.NONE, key);
        return true;
    }

    /** Ctrl, Shift or Alt let go with nothing else pressed: it is the key itself. */
    @Override
    public boolean keyReleased(KeyEvent e) {
        InputConstants.Key key = InputConstants.getKey(e);
        if (waits == null || !KeyModifier.isKeyCodeModifier(key)) return super.keyReleased(e);
        take(KeyModifier.NONE, key);
        return true;
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent e, boolean twice) {
        KeyMapping before = waits;
        if (super.mouseClicked(e, twice)) return true;
        if (before == null) return false;
        waits = null;
        return true;
    }

    /** What else this key does in the same place, or null. */
    private @Nullable Component other(KeyMapping key) {
        if (key.isUnbound()) return null;
        for (KeyMapping k : minecraft.options.keyMappings) if (k != key && k.same(key) && meet(key, k)) return Component.translatable("vexi.settings.key.also", Component.translatable(k.getName()));
        return null;
    }

    /** Whether two keys are ever asked at once. Most keys say they work everywhere, chat and walking too, but do nothing while a window is open: of the game's own only these do. */
    private boolean meet(KeyMapping ours, KeyMapping other) {
        IKeyConflictContext where = other.getKeyConflictContext();
        if (ours.getKeyConflictContext() != KeyConflictContext.GUI) return where != KeyConflictContext.GUI;
        if (where != KeyConflictContext.UNIVERSAL && where != KeyConflictContext.IN_GAME) return true;
        Options o = minecraft.options;
        boolean inWindows = other == o.keyInventory || other == o.keyDrop || other == o.keySwapOffhand || other == o.keyPickItem || List.of(o.keyHotbarSlots).contains(other);
        return inWindows && ours.getKeyModifier() == other.getKeyModifier();
    }

    // ---- drawing ----

    @Override
    public void extractBackground(GuiGraphicsExtractor g, int mx, int my, float a) {
        super.extractBackground(g, mx, my, a);
        Draw.panel(g, left, top, wide, high);
        g.fill(left + 7, top + 26, left + wide - 7, top + 27, Draw.LINE);
        int below = top + HEAD + MOST * LINE;
        g.fill(left + 7, below, left + wide - 7, below + 1, Draw.LINE);
        Row on = null;
        int at = -1;
        for (int i = 0; i < rows.size(); i++) {
            int y = top + HEAD + i * LINE;
            boolean over = mx >= left + 7 && mx < left + wide - 7 && my >= y - 1 && my < y + LINE - 2;
            if (over) g.fill(left + 7, y - 1, left + wide - 7, y + LINE - 2, 0xFFD2D2D2);
            Component also = tab == Tab.KEYS ? other(keys.get(i)) : null;
            g.text(font, rows.get(i).name, left + 10, y + 4, also == null ? Draw.TEXT : RED, false);
            if (over || on == null && getFocused() instanceof Choice c && c.isFocused() && c.getY() == y) {
                on = rows.get(i);
                at = i;
            }
        }
        if (on == null) return;
        List<FormattedCharSequence> tip = new ArrayList<>(font.split(on.tip, wide - 20));
        Component also = tab == Tab.KEYS ? other(keys.get(at)) : null;
        if (also != null) tip.addAll(font.split(also, wide - 20));
        for (int i = 0; i < Math.min(tip.size(), 2); i++) g.text(font, tip.get(i), left + 10, below + 4 + i * 10, Draw.SOFT, false);
    }

    /** A button in the window's own look. */
    private final class Choice extends AbstractButton {
        private final Component name;
        private final Supplier<Component> says;
        private final boolean number;
        private final @Nullable BooleanSupplier chosen;
        private final IntConsumer press;
        private int by = 1;

        /** chosen: for the tabs, whether it is the open one. */
        Choice(int x, int y, int width, Component name, Supplier<Component> says, boolean number, @Nullable BooleanSupplier chosen, IntConsumer press) {
            super(x, y, width, 15, says.get());
            this.name = name;
            this.says = says;
            this.number = number;
            this.chosen = chosen;
            this.press = press;
        }

        @Override
        public void onClick(MouseButtonEvent e, boolean twice) {
            by = number && e.x() < getX() + width / 2.0 ? -1 : 1;
            onPress(e);
            by = 1;
        }

        @Override
        public void onPress(InputWithModifiers input) {
            press.accept(by);
        }

        @Override
        protected void extractContents(GuiGraphicsExtractor g, int mx, int my, float a) {
            setMessage(says.get());
            boolean on = chosen == null || chosen.getAsBoolean();
            if (on || isHoveredOrFocused()) g.fill(getX(), getY(), getX() + width, getY() + height, chosen == null && isHoveredOrFocused() ? Draw.LIGHT : on ? CHOSEN : 0x40FFFFFF);
            if (on) g.outline(getX(), getY(), width, height, Draw.MID);
            int room = width - (number ? 28 : 6), w = font.width(getMessage());
            if (w <= room) g.text(font, getMessage(), getX() + (width - w) / 2, getY() + 4, on ? Draw.TEXT : Draw.SOFT, false);
            else Draw.smallText(g, font, getMessage().getVisualOrderText(), getX() + (width - w * Draw.small()) / 2, getY() + 5, Draw.TEXT, false);
            if (!number) return;
            boolean back = isHovered() && mx < getX() + width / 2;
            g.text(font, "<", getX() + 5, getY() + 4, back ? Draw.TEXT : Draw.MID, false);
            g.text(font, ">", getX() + width - 10, getY() + 4, isHovered() && !back ? Draw.TEXT : Draw.MID, false);
        }

        @Override
        protected MutableComponent createNarrationMessage() {
            return wrapDefaultNarrationMessage(name.equals(getMessage()) ? name : CommonComponents.joinForNarration(name, getMessage()));
        }

        @Override
        protected void updateWidgetNarration(NarrationElementOutput out) {
            defaultButtonNarrationText(out);
        }
    }

    // ---- ----

    @Override
    public void tick() {
        var player = minecraft.player;
        if (player != null && (!player.isAlive() || parent instanceof AbstractContainerScreen<?> c && c.getMenu() != player.containerMenu && !(c instanceof CreativeModeInventoryScreen))) minecraft.setScreen(null);   // the server closed the chest
    }

    @Override
    public void onClose() {
        minecraft.setScreen(parent);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    /** The same dark behind it as our other windows have, but for the title screen's. */
    @Override
    public boolean isInGameUi() {
        return minecraft.level != null;
    }
}
