package com.ak.vexi.client;

import com.ak.vexi.Nums;
import com.ak.vexi.Viewer;
import com.ak.vexi.api.Area;
import com.ak.vexi.api.Kind;
import com.ak.vexi.api.Work;
import com.ak.vexi.find.FindKinds;
import com.ak.vexi.loader.ClientLoader;
import com.ak.vexi.loader.ScreenListener;
import com.ak.vexi.tree.Guide;
import com.ak.vexi.tree.Plan;
import com.ak.vexi.tree.Pool;
import com.ak.vexi.tree.Stores.Store;
import com.ak.vexi.tree.Stores.Where;
import com.ak.vexi.tree.Stores;
import com.ak.vexi.tree.Thing;
import com.ak.vexi.tree.Trees;
import com.ak.vexi.tree.Way;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.math.Axis;
import net.minecraft.Util;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Supplier;

/** Leads through the pinned tree: the next step in the corner, a line around the chest or machine it is about, and a mark on the slots to take from. It only shows things. */
final class Guiding {
    private static final int LINE = 0xFFFFFFFF;
    /** A step is worked out again after so many blocks, as another chest may be nearer. */
    private static final double MOVED = 8;
    /** How often it looks whether a machine is done by now. */
    private static final int WAITS = 2000;

    /** What stands in the corner. below: changes while the player walks. */
    private record Said(Draw.Icon icon, @Nullable Thing thing, Component first, List<Supplier<@Nullable Component>> below, List<Pinned.Line> rows) {}

    private static @Nullable Guide guide;
    private static @Nullable Said said;
    private static @Nullable Where target;
    /** What stands there, if it could be seen. */
    private static @Nullable Block targetBlock;
    private static @Nullable Vec3 from;
    /** What was to be found last: it stays until it is there, whatever else is missing more. */
    private static @Nullable Thing finding;

    /** The chest or machine that is open, and what to take out of it. */
    private static @Nullable Store open;
    private static Map<Thing, Long> out = Map.of();
    private static @Nullable Pool had;
    private static int ticks;
    private static long worked;
    private static boolean failed;

    private Guiding() {}

    static void register() {
        ClientLoader.world(() -> {
            Minecraft mc = Minecraft.getInstance();
            if (mc.screen == null && target != null && !mc.options.hideGui && Pinned.shows()) guarded(() -> outline(mc, target));
        });
        ClientLoader.screens(new ScreenListener() {
            @Override
            public void draw(Screen screen, GuiGraphics g, int mx, int my) {
                if (open != null && !out.isEmpty() && screen instanceof AbstractContainerScreen<?> c) guarded(() -> marks(c, g));
            }

            @Override
            public void closing(Screen screen) {
                open = null;
            }
        });
    }

    /** What it shows is never worth a crash. */
    private static void guarded(Runnable what) {
        if (!failed) try {
            what.run();
        } catch (RuntimeException | LinkageError e) {
            Viewer.LOG.error("The guide failed, so it is off until the game starts again", e);
            failed = true;
            forget();
        }
    }

    static void forget() {
        guide = null;
        said = null;
        target = null;
        targetBlock = null;
        open = null;
    }

    /** Whether it has something to say; else what is missing shows as for any pin. */
    static boolean isOn() {
        return said != null && !failed;
    }

    /** Whether the step may be another one by now, though nothing was picked up. */
    static boolean isStale() {
        var player = Minecraft.getInstance().player;
        return from == null || player == null || targetBlock != null && Chests.isHere(target) && at(target) != targetBlock || player.position().distanceToSqr(from) > MOVED * MOVED || guide != null && guide.step instanceof Guide.Take t && !t.ready() && Util.getMillis() - worked > WAITS;
    }

    // ---- the next step ----

    static void work(List<Trees.Tree> on, Pool owned) {
        guarded(() -> {
            var player = Minecraft.getInstance().player;
            forget();
            from = player.position();
            worked = Util.getMillis();
            guide = guide(on, owned);
            if (guide.step == null) return;
            finding = guide.step instanceof Guide.Find f ? f.thing() : null;
            said = guide.step instanceof Guide.Take t ? take(t) : guide.step instanceof Guide.Find f ? find(f) : make((Guide.Make) guide.step);
            targetBlock = target != null && Chests.isHere(target) ? at(target) : null;
        });
    }

    private static Guide guide(List<Trees.Tree> on, Pool owned) {
        Trees trees = MyTrees.trees;
        return Guide.of(on, trees, MyTrees.ways(), new Guide.Asked(owned, trees.chests ? Chests.all() : List.of(), Chests.machines(), Chests::far, finding, Minecraft.getInstance().player.getInventory().getFreeSlot() >= 0, System.currentTimeMillis()));
    }

    private static Said take(Guide.Take t) {
        Store s = t.from();
        target = s.where().equals(Where.ENDER) ? Chests.used(List.of(Blocks.ENDER_CHEST)) : s.where().isPlace() ? s.where() : null;
        Component name = Component.literal(s.name());
        List<Pinned.Line> rows = new ArrayList<>();
        t.things().forEach((thing, n) -> rows.add(row(thing, n)));
        ItemStack icon = t.machine() ? block(s.where()) : new ItemStack(s.where().equals(Where.ENDER) ? Items.ENDER_CHEST : Items.CHEST);
        List<Supplier<@Nullable Component>> below = new ArrayList<>(List.of(() -> away(name)));
        if (!t.ready()) below.add(() -> Component.translatable("vexi.guide.waits"));
        return new Said(new Draw.Icon(icon.isEmpty() ? new ItemStack(Items.FURNACE) : icon), null, Component.translatable(t.machine() ? "vexi.guide.machine" : "vexi.guide.chest"), below, rows);
    }

    private static ItemStack block(Where where) {
        return Chests.isHere(where) ? new ItemStack(at(where)) : ItemStack.EMPTY;
    }

    private static Block at(Where where) {
        return Minecraft.getInstance().level.getBlockState(where.pos()).getBlock();
    }

    private static Said find(Guide.Find f) {
        var player = Minecraft.getInstance().player;
        var here = player.level().dimension().location();
        List<Supplier<@Nullable Component>> below = new ArrayList<>();
        FindKinds.Hint hint = FindKinds.hint(ClientBook.finds(), f.thing().stack, here);
        if (hint != null) {
            boolean there = hint.dimension() == null || hint.dimension().equals(here);
            Component name = there ? hint.from() : Component.translatable("vexi.chest_seen", hint.from(), FindKinds.dimension(hint.dimension(), false));
            below.add(() -> name);
            if (hint.at() != null) below.add(hint::at);
            if (hint.at() != null && there) below.add(() -> Component.translatable("vexi.guide.you", player.getBlockY()));
        }
        List<Pinned.Line> rows = new ArrayList<>();
        for (Plan.Cost c : f.others()) rows.add(row(c.thing, c.left));
        return new Said(new Draw.Icon(f.thing().stack), f.thing(), Component.translatable("vexi.guide.find", TreeScreen.count(f.thing(), f.count(), true)), below, rows);
    }

    private static Said make(Guide.Make m) {
        Way way = m.make().way;
        target = Chests.used(stations(way));
        List<Pinned.Line> rows = new ArrayList<>();
        boolean table = way.kind().getPath().equals("crafting");
        double runs = Math.ceil(m.count() / way.makes(m.make().thing));
        for (Way.Part p : way.in()) {   // what a table takes the + lays out
            if (table && !p.any().get(0).isFluid()) continue;
            Thing thing = p.any().stream().filter(t -> guide.has(t)).findFirst().orElse(p.any().get(0));
            rows.add(row(thing, p.kept() ? p.count() : p.times((long) runs)));
        }
        Component name = TreeScreen.machine(way);
        return new Said(new Draw.Icon(way.station()), null, Component.translatable("vexi.pin.make", TreeScreen.count(m.make().thing, m.count(), true)), List.of(() -> away(name)), rows);
    }

    /** All blocks that make it. */
    private static List<Block> stations(Way way) {
        Set<Block> all = new LinkedHashSet<>();
        all.add(Block.byItem(way.station().getItem()));
        for (Kind<?> k : ClientBook.book().kinds()) if (k.id().equals(way.kind())) for (ItemStack s : k.stations()) all.add(Block.byItem(s.getItem()));
        for (Work w : way.works()) all.add(Block.byItem(w.machine().getItem()));
        all.remove(Blocks.AIR);
        return List.copyOf(all);
    }

    private static Pinned.Line row(Thing thing, long count) {
        return new Pinned.Line(thing, new Draw.Icon(thing.stack), thing.name(), TreeScreen.count(thing, count, false));
    }

    /** "Furnace, 3 blocks away", or only the name if nobody knows where one is. */
    private static Component away(Component name) {
        if (target == null) return name;
        if (!Chests.isInDimension(target)) return Component.translatable("vexi.chest_seen", name, FindKinds.dimension(new net.minecraft.resources.ResourceLocation(target.dimension()), false));
        double far = Math.sqrt(target.pos().distToCenterSqr(Minecraft.getInstance().player.position()));
        return far < 2.5 ? Component.translatable("vexi.chest_here", name) : Component.translatable("vexi.chest_at", name, String.valueOf(Math.round(far)));
    }

    // ---- while one plays ----

    static void tick(List<Trees.Tree> on) {
        ticks++;
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || failed) return;
        if (mc.screen instanceof AbstractContainerScreen<?> c) {
            if (ticks % 4 == 0) guarded(() -> look(c, on));
        }
    }

    /** What to take out of the chest that is open. */
    private static void look(AbstractContainerScreen<?> screen, List<Trees.Tree> on) {
        Store now = Chests.open(screen.getMenu());
        if (now == null) {
            open = null;
            return;
        }
        Pool owned = MyTrees.owned(null);
        owned.add(screen.getMenu().getCarried());
        if (open != null && open.things().equals(now.things()) && owned.equals(had)) return;
        open = now;
        had = owned;
        out = guide(on, owned).out(now);
    }

    /** Through walls, and only where it stands out against what is behind it: twelve edges would cover the block. */
    private static void outline(Minecraft mc, Where where) {
        if (!Chests.isHere(where)) return;
        AABB box = shape(mc, where.pos());
        BlockPos other = Stores.half(where.pos(), mc.level.getBlockState(where.pos()));
        if (other != null) box = box.minmax(shape(mc, other));
        Camera camera = mc.gameRenderer.getMainCamera();
        Vec3 eye = camera.getPosition();
        List<Vec3[]> edges = edges(box.inflate(0.003), eye);
        if (edges.isEmpty()) return;   // the player stands in it
        PoseStack view = RenderSystem.getModelViewStack();
        view.pushPose();
        view.setIdentity();
        view.mulPose(Axis.XP.rotationDegrees(camera.getXRot()));
        view.mulPose(Axis.YP.rotationDegrees(camera.getYRot() + 180));
        RenderSystem.applyModelViewMatrix();
        float fog = RenderSystem.getShaderFogStart();
        RenderSystem.setShaderFogStart(Float.MAX_VALUE);
        RenderSystem.disableDepthTest();
        RenderSystem.depthMask(false);
        RenderSystem.disableCull();
        RenderSystem.setShader(GameRenderer::getRendertypeLinesShader);
        RenderSystem.lineWidth(Math.max(2, mc.getWindow().getHeight() / 320F));
        BufferBuilder lines = Tesselator.getInstance().getBuilder();
        lines.begin(VertexFormat.Mode.LINES, DefaultVertexFormat.POSITION_COLOR_NORMAL);
        for (Vec3[] e : edges) {
            Vec3 along = e[1].subtract(e[0]).normalize();
            for (Vec3 p : e) lines.vertex(p.x - eye.x, p.y - eye.y, p.z - eye.z).color(LINE).normal((float) along.x, (float) along.y, (float) along.z).endVertex();
        }
        Tesselator.getInstance().end();
        RenderSystem.lineWidth(1);
        RenderSystem.enableCull();
        RenderSystem.depthMask(true);
        RenderSystem.enableDepthTest();
        RenderSystem.setShaderFogStart(fog);
        RenderSystem.getModelViewStack().popPose();
        RenderSystem.applyModelViewMatrix();
    }

    private static AABB shape(Minecraft mc, BlockPos pos) {
        var shape = mc.level.getBlockState(pos).getShape(mc.level, pos);
        return (shape.isEmpty() ? new AABB(BlockPos.ZERO) : shape.bounds()).move(pos);
    }

    /** The edges between a side the eye sees and one it does not. */
    static List<Vec3[]> edges(AABB box, Vec3 eye) {
        double[] low = {box.minX, box.minY, box.minZ}, high = {box.maxX, box.maxY, box.maxZ}, at = {eye.x, eye.y, eye.z};
        List<Vec3[]> all = new ArrayList<>();
        for (int along = 0; along < 3; along++) {
            int a = (along + 1) % 3, b = (along + 2) % 3;
            for (int i = 0; i < 4; i++) {
                boolean up = (i & 1) != 0, right = (i & 2) != 0;
                if ((up ? at[a] > high[a] : at[a] < low[a]) == (right ? at[b] > high[b] : at[b] < low[b])) continue;
                double[] p = new double[3], q = new double[3];
                p[a] = q[a] = up ? high[a] : low[a];
                p[b] = q[b] = right ? high[b] : low[b];
                p[along] = low[along];
                q[along] = high[along];
                all.add(new Vec3[]{new Vec3(p[0], p[1], p[2]), new Vec3(q[0], q[1], q[2])});
            }
        }
        return all;
    }

    // ---- drawing ----

    /** The slots to take from, and how many of each over the window. */
    private static void marks(AbstractContainerScreen<?> screen, GuiGraphics g) {
        Area window = ClientLoader.window(screen);
        var inventory = Minecraft.getInstance().player.getInventory();
        boolean chest = Chests.all().stream().anyMatch(s -> s.where().equals(open.where()));
        for (Slot s : screen.getMenu().slots) {   // in a chest the others go dark, as many slots have a light edge themselves
            if (s.container == inventory || !s.isActive()) continue;
            int x = window.x() + s.x, y = window.y() + s.y;
            if (s.hasItem() && out.containsKey(Thing.of(s.getItem()))) g.renderOutline(x - 1, y - 1, 18, 18, LINE);
            else if (chest) g.fill(x, y, x + 16, y + 16, 350, 0x90000000);   // over the items
        }
        Font font = Minecraft.getInstance().font;
        Component word = Component.translatable("vexi.guide.take");
        int y = window.y() - 23, w = font.width(word) + 12, n = 0;
        if (y < 0) return;
        for (var e : out.entrySet()) {
            int one = 22 + font.width(TreeScreen.count(e.getKey(), e.getValue(), false));
            if (w + one > window.w() && n > 0) break;
            w += one;
            n++;
        }
        int x = window.x();
        g.fill(x, y, x + w, y + 20, 0xC0000000);
        g.drawString(font, word, x + 5, y + 6, Pinned.SOFT, true);
        x += font.width(word) + 11;
        for (var e : out.entrySet()) {
            if (n-- == 0) break;
            Component count = TreeScreen.count(e.getKey(), e.getValue(), false);
            new Draw.Icon(e.getKey().stack).draw(g, x, y + 2, Util.getMillis());
            g.drawString(font, count, x + 18, y + 6, Draw.WHITE, true);
            x += 22 + font.width(count);
        }
    }

    /** Returns how high it is; at first (g is null) nothing is drawn. */
    static int draw(@Nullable GuiGraphics g, Font font, int x, int y, int w, int most, int lines, long now) {
        int top = y;
        if (g != null) {
            Pinned.icon(g, new Pinned.Line(said.thing, said.icon, said.first, Component.empty()), x + 3, y + 3, now);
            Pinned.text(g, font, said.first, x + 22, y + 2, most, Draw.WHITE);
        }
        y += 12;
        for (var s : said.below) {
            Component c = s.get();
            if (c == null) continue;
            if (g != null) Pinned.text(g, font, c, x + 22, y + 1, most, Pinned.SOFT);
            y += 11;
        }
        y = Math.max(y, top + 20) + 3;
        List<Pinned.Line> rows = rows(lines);
        if (rows.isEmpty()) return y - top;
        if (g != null) {
            g.fill(x + 4, y, x + w - 4, y + 1, Pinned.LINE);
            Pinned.rows(g, font, rows, x, y + 3, w, most, now);
        }
        y += 4 + Pinned.ROW * rows.size();
        if (said.rows.size() > rows.size()) {
            if (g != null) g.drawString(font, more(rows), x + 22, y + 2, Pinned.SOFT, true);
            y += 13;
        }
        return y - top;
    }

    private static Component more(List<Pinned.Line> rows) {
        return Component.translatable("vexi.pin.more", said.rows.size() - rows.size());
    }

    private static List<Pinned.Line> rows(int lines) {
        return said.rows.subList(0, Nums.clamp(lines, 0, said.rows.size()));
    }

    static int width(Font font, int most, int lines) {
        int w = Pinned.wide(font, said.first, most);
        for (var s : said.below) {
            Component c = s.get();
            if (c != null) w = Math.max(w, Pinned.wide(font, c, most));
        }
        List<Pinned.Line> rows = rows(lines);
        for (Pinned.Line l : rows) w = Math.max(w, Pinned.wide(font, l.name(), most - 14 - font.width(l.count())) + 14 + font.width(l.count()));
        return said.rows.size() > rows.size() ? Math.max(w, font.width(more(rows))) : w;
    }
}
