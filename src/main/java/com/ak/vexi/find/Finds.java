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
 * Where things are found: ores in the ground, what blocks and mobs drop, what lies in chests. Only the server knows it; it sends
 * this summary to each player who has the viewer too.
 */
public record Finds(List<Ore> ores, List<Source> sources) implements CustomPacketPayload {
    public static final Finds NONE = new Finds(List.of(), List.of());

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

    public enum Where { BLOCK, MOB, CHEST }

    /** A block, a mob or a chest and all it gives. id: the block's, the mob's or the loot table's. */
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
     */
    public record Loot(ItemStack item, List<Level> levels, float any, int only) {
        static final StreamCodec<RegistryFriendlyByteBuf, Loot> CODEC = StreamCodec.composite(
                ItemStack.STREAM_CODEC, Loot::item, Level.CODEC.apply(ByteBufCodecs.list()), Loot::levels, ByteBufCodecs.FLOAT, Loot::any, ByteBufCodecs.VAR_INT, Loot::only, Loot::new);

        public boolean is(int flag) {
            return (only & flag) != 0;
        }
    }

    /** The chance to be picked, and how many there are then: in one stack for a chest, in all for a block or a mob. */
    public record Level(float chance, int low, int high) {
        static final StreamCodec<ByteBuf, Level> CODEC = StreamCodec.composite(ByteBufCodecs.FLOAT, Level::chance, ByteBufCodecs.VAR_INT, Level::low, ByteBufCodecs.VAR_INT, Level::high, Level::new);
    }

    /** PLAYER: a player must kill it. TOOL: a tool other than these. GROWN: a crop must be ripe. STATE: not in every state of the block. UNSURE: it hangs on something we do not know, so its chance is not shown. */
    public static final int PLAYER = 1, SILK = 2, SHEARS = 4, TOOL = 8, GROWN = 16, STATE = 32, UNSURE = 64;

    public static final Type<Finds> TYPE = new Type<>(Viewer.id("finds"));
    public static final StreamCodec<RegistryFriendlyByteBuf, Finds> STREAM_CODEC = StreamCodec.composite(
            Ore.CODEC.apply(ByteBufCodecs.list()), Finds::ores, Source.CODEC.apply(ByteBufCodecs.list()), Finds::sources, Finds::new);

    /** Who wants it when it comes in; set by the client's side, so a server loads none of that. */
    public static Consumer<Finds> listener = f -> {};

    @Override
    public Type<Finds> type() {
        return TYPE;
    }

    /** How many facts are in it, for the log. */
    public int size() {
        int n = ores.size();
        for (Source s : sources) n += s.loot.size();
        return n;
    }
}
