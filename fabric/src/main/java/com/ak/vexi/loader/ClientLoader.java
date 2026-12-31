package com.ak.vexi.loader;

import com.ak.vexi.Viewer;
import com.ak.vexi.api.Area;
import com.ak.vexi.api.FluidStack;
import com.ak.vexi.api.client.Plugin;
import com.mojang.datafixers.util.Either;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.CommonLifecycleEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.fabricmc.fabric.api.event.player.UseItemCallback;
import net.fabricmc.fabric.api.transfer.v1.client.fluid.FluidVariantRendering;
import net.fabricmc.fabric.api.transfer.v1.fluid.FluidVariant;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipComponent;
import net.minecraft.client.gui.screens.inventory.tooltip.DefaultTooltipPositioner;
import net.minecraft.client.multiplayer.SessionSearchTrees;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.inventory.tooltip.TooltipComponent;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeManager;
import net.minecraft.world.level.Level;
import org.jspecify.annotations.Nullable;
import org.objectweb.asm.AnnotationVisitor;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;

import java.io.IOException;
import java.io.InputStream;
import java.lang.annotation.Annotation;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.function.Consumer;
import java.util.function.Predicate;

/** What only the mod loader knows, on the client. There is one class of this name for each loader, with the same methods. */
public final class ClientLoader {
    private static final List<ScreenListener> SCREENS = new ArrayList<>();
    private static final List<Consumer<List<Either<FormattedText, TooltipComponent>>>> TOOLTIPS = new ArrayList<>();
    private static final List<Consumer<RecipeManager>> RECIPES = new ArrayList<>();

    /** For our mixins: the window did nothing with the key, whatever it says. */
    public static boolean unused;

    private ClientLoader() {}

    public static void send(CustomPacketPayload what) {
        ClientPlayNetworking.send(what);
    }

    /** Each time the world was drawn, before the hand and all that is flat. */
    public static void world(Runnable what) {
        WorldRenderEvents.LAST.register(world -> what.run());
    }

    /** After each of the game's ticks. */
    public static void tick(Runnable what) {
        ClientTickEvents.END_CLIENT_TICK.register(client -> what.run());
    }

    public static void joined(Consumer<LocalPlayer> what) {
        ClientPlayConnectionEvents.JOIN.register((connection, sender, client) -> what.accept(client.player));
    }

    public static void left(Runnable what) {
        ClientPlayConnectionEvents.DISCONNECT.register((connection, client) -> {
            if (client.isSameThread()) what.run();
            else client.execute(what);
        });
    }

    /** The server sent its recipes. */
    public static void recipes(Consumer<RecipeManager> what) {
        RECIPES.add(what);
    }

    /** For our mixin. */
    public static void received(RecipeManager recipes) {
        RECIPES.forEach(r -> r.accept(recipes));
    }

    /** The server sent its tags. */
    public static void tags(Runnable what) {
        CommonLifecycleEvents.TAGS_LOADED.register((registries, client) -> {
            if (client) what.run();
        });
    }

    /** The lines of our tooltips before they are shown; they may be changed. Here other mods add theirs to an item's lines long before that. */
    public static void tooltips(Consumer<List<Either<FormattedText, TooltipComponent>>> what) {
        TOOLTIPS.add(what);
    }

    /** What the player here clicks on with the right button. */
    public interface Clicks {
        void block(Player player, Level level, BlockPos pos);

        /** Something that moves, or what is in the hand. */
        void other();
    }

    public static void clicks(Clicks clicks) {
        UseBlockCallback.EVENT.register((player, level, hand, hit) -> {
            if (level.isClientSide()) clicks.block(player, level, hit.getBlockPos());
            return InteractionResult.PASS;
        });
        UseEntityCallback.EVENT.register((player, level, hand, entity, hit) -> {
            if (level.isClientSide()) clicks.other();
            return InteractionResult.PASS;
        });
        UseItemCallback.EVENT.register((player, level, hand) -> {
            if (level.isClientSide()) clicks.other();
            return InteractionResultHolder.pass(player.getItemInHand(hand));
        });
    }

    /** Fills the search of a creative tab, as the creative screen does. */
    public static void search(SessionSearchTrees trees, HolderLookup.Provider registries, CreativeModeTab tab, List<ItemStack> in) {
        trees.updateCreativeTooltips(registries, in);
        trees.updateCreativeTags(in);
    }

    /** The names of the classes under "vexi" in the entrypoints of the mods' fabric.mod.json, if all mods are there that their mark says they need. */
    public static List<String> marked(Class<? extends Annotation> mark) {
        return FabricLoader.getInstance().getEntrypointContainers(Viewer.ID, Plugin.class).stream().map(e -> e.getDefinition()).filter(name -> needs(name, mark).stream().allMatch(Loader::has)).sorted().toList();
    }

    /** Read from the file, as the class itself can not be loaded without the mods it needs. */
    private static List<String> needs(String name, Class<? extends Annotation> mark) {
        List<String> needs = new ArrayList<>();
        try (InputStream in = ClientLoader.class.getClassLoader().getResourceAsStream(name.replace('.', '/') + ".class")) {
            if (in != null) new ClassReader(in).accept(new ClassVisitor(Opcodes.ASM9) {
                @Override
                public @Nullable AnnotationVisitor visitAnnotation(String type, boolean visible) {
                    return !type.equals(Type.getDescriptor(mark)) ? null : new AnnotationVisitor(Opcodes.ASM9) {
                        @Override
                        public AnnotationVisitor visitArray(String what) {
                            return new AnnotationVisitor(Opcodes.ASM9) {
                                @Override
                                public void visit(String none, Object value) {
                                    if (what.equals("needs")) needs.add(value.toString());
                                }
                            };
                        }
                    };
                }
            }, ClassReader.SKIP_CODE | ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
        } catch (IOException | RuntimeException e) {
            Viewer.LOG.error("The plugin {} could not be read", name, e);
        }
        return needs;
    }

    public static void screens(ScreenListener l) {
        SCREENS.add(l);
        ScreenEvents.AFTER_INIT.register((client, screen, w, h) -> l.placed(screen));
    }

    /** For our mixins: tells all. */
    public static void tell(Consumer<ScreenListener> what) {
        SCREENS.forEach(what);
    }

    /** For our mixins: whether one took it, then those after it are not asked. */
    public static boolean took(Predicate<ScreenListener> what) {
        for (ScreenListener l : SCREENS) if (what.test(l)) return true;
        return false;
    }

    /** Whether the server takes this; only while the player is in a world. */
    public static boolean hears(CustomPacketPayload.Type<?> type) {
        return ClientPlayNetworking.canSend(type);
    }

    /** Whether the creative tab has a search bar. */
    public static boolean searched(CreativeModeTab tab) {
        return tab.getType() == CreativeModeTab.Type.SEARCH;
    }

    /** Where the window of a screen with slots lies. */
    public static Area window(AbstractContainerScreen<?> screen) {
        return new Area(screen.leftPos, screen.topPos, screen.imageWidth, screen.imageHeight);
    }

    /** The slot under the mouse. */
    public static @Nullable Slot hovered(AbstractContainerScreen<?> screen) {
        return screen.hoveredSlot;
    }

    public static TextureAtlasSprite texture(FluidStack liquid) {
        return Objects.requireNonNull(FluidVariantRendering.getSprite(FluidVariant.of(liquid.getFluid())));
    }

    /** What a liquid's texture is coloured with. */
    public static int colour(FluidStack liquid) {
        return FluidVariantRendering.getColor(FluidVariant.of(liquid.getFluid()));
    }

    /** A tooltip of text and pictures beside the mouse, in lines that fit on the screen. of: the item it is about, or none. */
    public static void show(GuiGraphics g, Font font, List<Either<FormattedText, TooltipComponent>> lines, ItemStack of, int mx, int my) {
        List<Either<FormattedText, TooltipComponent>> all = new ArrayList<>(lines);
        TOOLTIPS.forEach(t -> t.accept(all));
        int widest = all.stream().mapToInt(l -> l.map(font::width, picture -> 0)).max().orElse(0);
        // the game never breaks a line, so one that fits neither right nor left of the mouse would leave the screen
        int most = mx + 12 + widest + 4 <= g.guiWidth() || mx - 16 - widest >= 4 ? Integer.MAX_VALUE : mx > g.guiWidth() / 2 ? mx - 20 : g.guiWidth() - 16 - mx;
        List<ClientTooltipComponent> parts = new ArrayList<>();
        for (var line : all) line.ifLeft(text -> {
            if (font.width(text) <= most) parts.add(ClientTooltipComponent.create(Language.getInstance().getVisualOrder(text)));
            else font.split(text, most).forEach(part -> parts.add(ClientTooltipComponent.create(part)));
        }).ifRight(picture -> parts.add(ClientTooltipComponent.create(picture)));
        g.renderTooltipInternal(font, parts, mx, my, DefaultTooltipPositioner.INSTANCE);
    }
}
