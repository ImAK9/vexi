package com.ak.vexi.find;

import com.ak.vexi.Viewer;
import io.netty.buffer.ByteBuf;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

import java.util.List;
import java.util.function.Consumer;

/**
 * Where things are found: ores in the ground, what blocks and mobs drop or give, what lies in chests, what is fished, bartered,
 * brushed out and traded. Only the server knows it; it sends this summary to each player who has the viewer too.
 */
public record Finds(List<Ore> ores, List<Source> sources, List<Trade> trades) implements CustomPacketPayload {
    public static final Finds NONE = new Finds(List.of(), List.of(), List.of());

    /**
     * One ore in one dimension, or in some of its biomes.
     *
     * @param blocks the ore in each kind of stone
     * @param gives  what those blocks drop, if not themselves
     * @param bottom the lowest and (top) the highest height there is
     * @param from   the height amounts begins at; the most is 65535, the rest in proportion
     * @param veins  how often a chunk tries to place one, 0 if that is not known or most tries are in the air
     * @param size   how many blocks a vein in solid stone has on average, 0 if that is not known
     * @param biomes the only biomes it is in, none if it is in most of the dimension
     */
    public record Ore(ResourceLocation dimension, List<Item> blocks, List<ItemStack> gives, int bottom, int top, int from, List<Integer> amounts, float veins, float size, List<ResourceLocation> biomes) {
        private static final StreamCodec<RegistryFriendlyByteBuf, List<Item>> ITEMS = ByteBufCodecs.registry(Registries.ITEM).apply(ByteBufCodecs.list());
        private static final StreamCodec<RegistryFriendlyByteBuf, List<ItemStack>> GIVES = ItemStack.STREAM_CODEC.apply(ByteBufCodecs.list());
        private static final StreamCodec<io.netty.buffer.ByteBuf, List<Integer>> AMOUNTS = ByteBufCodecs.VAR_INT.apply(ByteBufCodecs.list());
        private static final StreamCodec<io.netty.buffer.ByteBuf, List<ResourceLocation>> BIOMES = ResourceLocation.STREAM_CODEC.apply(ByteBufCodecs.list());
        static final StreamCodec<RegistryFriendlyByteBuf, Ore> CODEC = StreamCodec.of((buf, o) -> {
            buf.writeResourceLocation(o.dimension);
            ITEMS.encode(buf, o.blocks);
            GIVES.encode(buf, o.gives);
            buf.writeVarInt(o.bottom);
            buf.writeVarInt(o.top);
            buf.writeVarInt(o.from);
            AMOUNTS.encode(buf, o.amounts);
            buf.writeFloat(o.veins);
            buf.writeFloat(o.size);
            BIOMES.encode(buf, o.biomes);
        }, buf -> new Ore(buf.readResourceLocation(), ITEMS.decode(buf), GIVES.decode(buf), buf.readVarInt(), buf.readVarInt(), buf.readVarInt(), AMOUNTS.decode(buf), buf.readFloat(), buf.readFloat(), BIOMES.decode(buf)));
    }

    /** GIFT: what a mob gives without being killed. BRUSH: what lies in suspicious sand and gravel. */
    public enum Where { BLOCK, MOB, GIFT, FISHING, BARTER, BRUSH, CHEST }

    /** A block, a mob or a chest and all it gives. id: the block's or the mob's, else the loot table's. */
    public record Source(Where where, ResourceLocation id, List<Loot> loot) {
        static final StreamCodec<RegistryFriendlyByteBuf, Source> CODEC = StreamCodec.composite(
                ByteBufCodecs.idMapper(i -> Where.values()[i], Where::ordinal), Source::where, ResourceLocation.STREAM_CODEC, Source::id, Loot.CODEC.apply(ByteBufCodecs.list()), Source::loot, Source::new);
    }

    /**
     * One thing that is given.
     *
     * @param levels without Fortune or Looting first, then with levels 1 to 3 if they change anything
     * @param any    the chance that there is at least one: lower than the chance to be picked if zero of it can be picked
     * @param only   when it is given at all, the flags below together
     * @param biomes the only biomes it is given in, none for all
     */
    public record Loot(ItemStack item, List<Level> levels, float any, int only, List<ResourceLocation> biomes) {
        static final StreamCodec<RegistryFriendlyByteBuf, Loot> CODEC = StreamCodec.composite(
                ItemStack.STREAM_CODEC, Loot::item, Level.CODEC.apply(ByteBufCodecs.list()), Loot::levels, ByteBufCodecs.FLOAT, Loot::any, ByteBufCodecs.VAR_INT, Loot::only,
                ResourceLocation.STREAM_CODEC.apply(ByteBufCodecs.list()), Loot::biomes, Loot::new);

        public boolean is(int flag) {
            return (only & flag) != 0;
        }

        Loot but(int only) {
            return new Loot(item, levels, any, only, biomes);
        }
    }

    /** The chance to be picked, and how many there are then: in one stack for a chest, in all for a block or a mob. */
    public record Level(float chance, int low, int high) {
        static final StreamCodec<ByteBuf, Level> CODEC = StreamCodec.composite(ByteBufCodecs.FLOAT, Level::chance, ByteBufCodecs.VAR_INT, Level::low, ByteBufCodecs.VAR_INT, Level::high, Level::new);
    }

    /** PLAYER: a player must kill it, or for fishing the water must be open. TOOL: a tool other than these. GROWN: a crop must be ripe. STATE: not in every state of the block. UNSURE: it hangs on something we do not know, so its chance is not shown. */
    public static final int PLAYER = 1, SILK = 2, SHEARS = 4, TOOL = 8, GROWN = 16, STATE = 32, UNSURE = 64, KIND = 128;

    /**
     * What a villager or the wandering trader offers.
     *
     * @param who     the profession, or {@link #WANDERER}
     * @param level   1 to 5, 0 for the wandering trader
     * @param low     how many of the first thing it wants, at least and (high) at most
     * @param from    how many of these villagers offer it, 0 to 1, up to (to) if that hangs on where they are from; both 0 if it is not known
     * @param uses    how often it can be traded before it is sold out, 0 if that is not known
     * @param with    the flags below together
     * @param origins the only kinds of villagers that offer it, none for all
     */
    public record Trade(ResourceLocation who, int level, List<ItemStack> wants, int low, int high, ItemStack gives, float from, float to, int uses, int with, List<ResourceLocation> origins) {
        private static final StreamCodec<RegistryFriendlyByteBuf, List<ItemStack>> WANTS = ItemStack.STREAM_CODEC.apply(ByteBufCodecs.list());
        private static final StreamCodec<ByteBuf, List<ResourceLocation>> ORIGINS = ResourceLocation.STREAM_CODEC.apply(ByteBufCodecs.list());
        static final StreamCodec<RegistryFriendlyByteBuf, Trade> CODEC = StreamCodec.of((buf, t) -> {
            buf.writeResourceLocation(t.who).writeVarInt(t.level);
            WANTS.encode(buf, t.wants);
            buf.writeVarInt(t.low).writeVarInt(t.high);
            ItemStack.STREAM_CODEC.encode(buf, t.gives);
            buf.writeFloat(t.from);
            buf.writeFloat(t.to);
            buf.writeVarInt(t.uses).writeVarInt(t.with);
            ORIGINS.encode(buf, t.origins);
        }, buf -> new Trade(buf.readResourceLocation(), buf.readVarInt(), WANTS.decode(buf), buf.readVarInt(), buf.readVarInt(), ItemStack.STREAM_CODEC.decode(buf), buf.readFloat(), buf.readFloat(), buf.readVarInt(), buf.readVarInt(), ORIGINS.decode(buf)));
        /** ENCHANTED: with enchantments nobody knows before. RANDOM: its colour, potion or effect is not known before. */
        public static final int ENCHANTED = 1, RANDOM = 2;
        public static final ResourceLocation WANDERER = ResourceLocation.withDefaultNamespace("wandering_trader");
    }

    /** The number goes up when what is sent changes: a game with another number is sent nothing instead of something it can not read. */
    public static final Type<Finds> TYPE = new Type<>(Viewer.id("finds_2"));
    public static final StreamCodec<RegistryFriendlyByteBuf, Finds> STREAM_CODEC = StreamCodec.composite(
            Ore.CODEC.apply(ByteBufCodecs.list()), Finds::ores, Source.CODEC.apply(ByteBufCodecs.list()), Finds::sources, Trade.CODEC.apply(ByteBufCodecs.list()), Finds::trades, Finds::new);

    /** Who wants it when it comes in; set by the client's side, so a server loads none of that. */
    public static Consumer<Finds> listener = f -> {};

    @Override
    public Type<Finds> type() {
        return TYPE;
    }

    /** How many facts are in it, for the log. */
    public int size() {
        int n = ores.size() + trades.size();
        for (Source s : sources) n += s.loot.size();
        return n;
    }
}
