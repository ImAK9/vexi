package com.ak.vexi.loader;

import com.ak.vexi.api.Area;
import com.ak.vexi.client.Click;
import com.ak.vexi.client.Press;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.datafixers.util.Either;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.multiplayer.SessionSearchTrees;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.inventory.tooltip.TooltipComponent;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeManager;
import net.minecraft.world.level.Level;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.client.CreativeModeTabSearchRegistry;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RecipesUpdatedEvent;
import net.neoforged.neoforge.client.event.ContainerScreenEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.client.event.RenderTooltipEvent;
import net.neoforged.neoforge.client.event.ScreenEvent;
import net.neoforged.neoforge.client.extensions.common.IClientFluidTypeExtensions;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.TagsUpdatedEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import org.jspecify.annotations.Nullable;
import org.objectweb.asm.Type;

import java.lang.annotation.Annotation;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.function.Consumer;

/** What only the mod loader knows, on the client. There is one class of this name for each loader, with the same methods. */
public final class ClientLoader {
    private ClientLoader() {}

    public static void send(CustomPacketPayload what) {
        PacketDistributor.sendToServer(what);
    }

    /** Each time the world was drawn, before the hand and all that is flat. */
    public static void world(Runnable what) {
        NeoForge.EVENT_BUS.addListener((RenderLevelStageEvent e) -> {
            if (e.getStage() == RenderLevelStageEvent.Stage.AFTER_LEVEL) what.run();
        });
    }

    /** After each of the game's ticks. */
    public static void tick(Runnable what) {
        NeoForge.EVENT_BUS.addListener((ClientTickEvent.Post e) -> what.run());
    }

    public static void joined(Consumer<LocalPlayer> what) {
        NeoForge.EVENT_BUS.addListener((ClientPlayerNetworkEvent.LoggingIn e) -> what.accept(e.getPlayer()));
    }

    public static void left(Runnable what) {
        NeoForge.EVENT_BUS.addListener((ClientPlayerNetworkEvent.LoggingOut e) -> what.run());
    }

    /** The server sent its recipes. */
    public static void recipes(Consumer<RecipeManager> what) {
        NeoForge.EVENT_BUS.addListener((RecipesUpdatedEvent e) -> what.accept(e.getRecipeManager()));
    }

    /** The server sent its tags. */
    public static void tags(Runnable what) {
        NeoForge.EVENT_BUS.addListener((TagsUpdatedEvent e) -> {
            if (e.getUpdateCause() == TagsUpdatedEvent.UpdateCause.CLIENT_PACKET_RECEIVED) what.run();
        });
    }

    /** The lines of a thing's tooltip, after every other mod had its say; they may be changed. */
    public static void tooltips(Consumer<List<Either<FormattedText, TooltipComponent>>> what) {
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, (RenderTooltipEvent.GatherComponents e) -> what.accept(e.getTooltipElements()));
    }

    /** What the player here clicks on with the right button. */
    public interface Clicks {
        void block(Player player, Level level, BlockPos pos);

        /** Something that moves, or what is in the hand. */
        void other();
    }

    public static void clicks(Clicks clicks) {
        NeoForge.EVENT_BUS.addListener((PlayerInteractEvent.RightClickBlock e) -> {
            if (e.getLevel().isClientSide()) clicks.block(e.getEntity(), e.getLevel(), e.getPos());
        });
        NeoForge.EVENT_BUS.addListener((PlayerInteractEvent.EntityInteract e) -> {
            if (e.getLevel().isClientSide()) clicks.other();
        });
        NeoForge.EVENT_BUS.addListener((PlayerInteractEvent.RightClickItem e) -> {
            if (e.getLevel().isClientSide()) clicks.other();
        });
    }

    /** Fills the search of a creative tab, as the creative screen does. */
    public static void search(SessionSearchTrees trees, HolderLookup.Provider registries, CreativeModeTab tab, List<ItemStack> in) {
        trees.updateCreativeTooltips(registries, in, CreativeModeTabSearchRegistry.getNameSearchKey(tab));
        trees.updateCreativeTags(in, CreativeModeTabSearchRegistry.getTagSearchKey(tab));
    }

    /** The names of the classes that carry this mark, if all mods are there that they need. */
    public static List<String> marked(Class<? extends Annotation> mark) {
        String name = Type.getDescriptor(mark);
        return ModList.get().getAllScanData().stream().flatMap(d -> d.getAnnotations().stream()).filter(a -> a.annotationType().getDescriptor().equals(name))
                .sorted(Comparator.comparing(a -> a.clazz().getClassName()))
                .filter(a -> !(a.annotationData().get("needs") instanceof Collection<?> needs) || needs.stream().allMatch(n -> Loader.has(n.toString())))
                .map(a -> a.clazz().getClassName()).toList();
    }

    public static void screens(ScreenListener l) {
        var bus = NeoForge.EVENT_BUS;
        bus.addListener((ScreenEvent.Opening e) -> l.opening(e.getNewScreen()));
        bus.addListener((ScreenEvent.Init.Post e) -> l.placed(e.getScreen()));
        bus.addListener((ScreenEvent.Closing e) -> l.closing(e.getScreen()));
        // a window with slots draws its tooltips and what hangs on the mouse after this, so those lie over what is drawn here
        bus.addListener((ContainerScreenEvent.Render.Foreground e) -> {
            GuiGraphics g = e.getGuiGraphics();
            g.pose().pushPose();
            g.pose().translate(-e.getContainerScreen().getGuiLeft(), -e.getContainerScreen().getGuiTop(), 0);
            RenderSystem.enableDepthTest();
            l.draw(e.getContainerScreen(), g, e.getMouseX(), e.getMouseY());
            g.flush();
            RenderSystem.disableDepthTest();   // as it was
            g.pose().popPose();
        });
        bus.addListener((ScreenEvent.Render.Post e) -> {
            if (!(e.getScreen() instanceof AbstractContainerScreen<?>)) l.draw(e.getScreen(), e.getGuiGraphics(), e.getMouseX(), e.getMouseY());
        });
        bus.addListener(EventPriority.HIGHEST, (ScreenEvent.Render.Pre e) -> l.frame());
        bus.addListener(EventPriority.LOWEST, (ScreenEvent.Render.Post e) -> l.last(e.getGuiGraphics()));
        bus.addListener((ScreenEvent.RenderInventoryMobEffects e) -> {
            if (l.smallEffects()) e.setCompact(true);
        });
        bus.addListener(EventPriority.HIGH, (ScreenEvent.MouseButtonPressed.Pre e) -> {   // before JEI, which has the machines' arrows too
            if (l.pressed(e.getScreen(), new Click(e.getMouseX(), e.getMouseY(), e.getButton()))) e.setCanceled(true);
        });
        bus.addListener((ScreenEvent.MouseButtonReleased.Pre e) -> {
            if (l.released(e.getScreen(), new Click(e.getMouseX(), e.getMouseY(), e.getButton()))) e.setCanceled(true);
        });
        bus.addListener((ScreenEvent.MouseDragged.Pre e) -> {
            if (l.dragged(e.getScreen(), new Click(e.getMouseX(), e.getMouseY(), e.getMouseButton()), e.getDragX(), e.getDragY())) e.setCanceled(true);
        });
        bus.addListener((ScreenEvent.MouseScrolled.Pre e) -> {
            if (l.scrolled(e.getScreen(), e.getMouseX(), e.getMouseY(), e.getScrollDeltaY())) e.setCanceled(true);
        });
        bus.addListener(EventPriority.HIGH, (ScreenEvent.KeyPressed.Pre e) -> {   // JEI has the same keys and takes them before the screen, so with it there we must be earlier
            if (l.keyBefore(e.getScreen(), press(e))) e.setCanceled(true);
        });
        bus.addListener((ScreenEvent.KeyPressed.Post e) -> {
            if (l.keyAfter(e.getScreen(), press(e))) e.setCanceled(true);
        });
        bus.addListener((ScreenEvent.CharacterTyped.Pre e) -> {
            if (l.typed(e.getScreen(), e.getCodePoint(), e.getModifiers())) e.setCanceled(true);
        });
    }

    private static Press press(ScreenEvent.KeyPressed e) {
        return new Press(e.getKeyCode(), e.getScanCode(), e.getModifiers());
    }

    /** Whether the server takes this; only while the player is in a world. */
    public static boolean hears(CustomPacketPayload.Type<?> type) {
        return Minecraft.getInstance().getConnection().hasChannel(type);
    }

    /** Whether the creative tab has a search bar. */
    public static boolean searched(CreativeModeTab tab) {
        return tab.hasSearchBar();
    }

    /** Where the window of a screen with slots lies. */
    public static Area window(AbstractContainerScreen<?> screen) {
        return new Area(screen.getGuiLeft(), screen.getGuiTop(), screen.getXSize(), screen.getYSize());
    }

    /** The slot under the mouse. */
    public static @Nullable Slot hovered(AbstractContainerScreen<?> screen) {
        return screen.getSlotUnderMouse();
    }

    public static TextureAtlasSprite texture(FluidStack liquid) {
        return Minecraft.getInstance().getTextureAtlas(InventoryMenu.BLOCK_ATLAS).apply(IClientFluidTypeExtensions.of(liquid.getFluid()).getStillTexture(liquid));
    }

    /** What a liquid's texture is coloured with. */
    public static int colour(FluidStack liquid) {
        return IClientFluidTypeExtensions.of(liquid.getFluid()).getTintColor(liquid);
    }

    /** A tooltip of text and pictures beside the mouse, in lines that fit on the screen. of: the item it is about, or none. */
    public static void show(GuiGraphics g, Font font, List<Either<FormattedText, TooltipComponent>> lines, ItemStack of, int mx, int my) {
        g.renderComponentTooltipFromElements(font, lines, mx, my, of);
    }
}
