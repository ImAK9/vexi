package com.ak.vexi.loader;

import com.mojang.datafixers.util.Either;
import net.minecraft.client.multiplayer.SessionSearchTrees;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.world.entity.player.Player;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.world.inventory.tooltip.TooltipComponent;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeMap;
import net.minecraft.world.level.Level;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.client.CreativeModeTabSearchRegistry;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RecipesReceivedEvent;
import net.neoforged.neoforge.client.event.RenderTooltipEvent;
import net.neoforged.neoforge.client.event.ScreenEvent;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.TagsUpdatedEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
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
        ClientPacketDistributor.sendToServer(what);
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
    public static void recipes(Consumer<RecipeMap> what) {
        NeoForge.EVENT_BUS.addListener((RecipesReceivedEvent e) -> what.accept(e.getRecipeMap()));
    }

    /** The server sent its tags. */
    public static void tags(Runnable what) {
        NeoForge.EVENT_BUS.addListener((TagsUpdatedEvent.ClientPacketReceived e) -> what.run());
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
        bus.addListener((ScreenEvent.Render.Foreground e) -> l.draw(e.getScreen(), e.getGuiGraphics(), e.getMouseX(), e.getMouseY()));
        bus.addListener((ScreenEvent.RenderInventoryMobEffects e) -> {
            if (l.smallEffects()) e.setCompact(true);
        });
        bus.addListener(EventPriority.HIGH, (ScreenEvent.MouseButtonPressed.Pre e) -> {   // before JEI, which has the machines' arrows too
            if (l.pressed(e.getScreen(), e.getMouseButtonEvent(), e.isDoubleClick())) e.setCanceled(true);
        });
        bus.addListener((ScreenEvent.MouseButtonReleased.Pre e) -> {
            if (l.released(e.getScreen(), e.getMouseButtonEvent())) e.setCanceled(true);
        });
        bus.addListener((ScreenEvent.MouseDragged.Pre e) -> {
            if (l.dragged(e.getScreen(), e.getMouseButtonEvent(), e.getDragX(), e.getDragY())) e.setCanceled(true);
        });
        bus.addListener((ScreenEvent.MouseScrolled.Pre e) -> {
            if (l.scrolled(e.getScreen(), e.getMouseX(), e.getMouseY(), e.getScrollDeltaY())) e.setCanceled(true);
        });
        bus.addListener(EventPriority.HIGH, (ScreenEvent.KeyPressed.Pre e) -> {   // JEI has the same keys and takes them before the screen, so with it there we must be earlier
            if (l.keyBefore(e.getScreen(), e.getKeyEvent())) e.setCanceled(true);
        });
        bus.addListener((ScreenEvent.KeyPressed.Post e) -> {
            if (l.keyAfter(e.getScreen(), e.getKeyEvent())) e.setCanceled(true);
        });
        bus.addListener((ScreenEvent.CharacterTyped.Pre e) -> {
            if (l.typed(e.getScreen(), e.getCharacterEvent())) e.setCanceled(true);
        });
        bus.addListener((ScreenEvent.Preedit.Pre e) -> {
            if (l.composing(e.getScreen(), e.getPreeditEvent())) e.setCanceled(true);
        });
    }
}
