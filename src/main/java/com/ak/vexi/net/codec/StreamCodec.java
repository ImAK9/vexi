package com.ak.vexi.net.codec;

import net.minecraft.network.FriendlyByteBuf;

import java.util.function.BiConsumer;
import java.util.function.BiFunction;
import java.util.function.Function;

/** Writes something into a packet and reads it again. Minecraft has this itself from 1.20.5 on, under the same name. */
public interface StreamCodec<B extends FriendlyByteBuf, T> {
    void encode(B buf, T what);

    T decode(B buf);

    default <R> StreamCodec<B, R> apply(Function<StreamCodec<B, T>, StreamCodec<B, R>> with) {
        return with.apply(this);
    }

    static <B extends FriendlyByteBuf, T> StreamCodec<B, T> of(BiConsumer<B, T> write, Function<B, T> read) {
        return new StreamCodec<>() {
            @Override
            public void encode(B buf, T what) {
                write.accept(buf, what);
            }

            @Override
            public T decode(B buf) {
                return read.apply(buf);
            }
        };
    }

    interface Three<X, Y, Z, T> {
        T make(X x, Y y, Z z);
    }

    interface Four<X, Y, Z, W, T> {
        T make(X x, Y y, Z z, W w);
    }

    interface Five<X, Y, Z, W, V, T> {
        T make(X x, Y y, Z z, W w, V v);
    }

    static <B extends FriendlyByteBuf, X, T> StreamCodec<B, T> composite(StreamCodec<? super B, X> x, Function<T, X> getX, Function<X, T> make) {
        return of((buf, t) -> x.encode(buf, getX.apply(t)), buf -> make.apply(x.decode(buf)));
    }

    static <B extends FriendlyByteBuf, X, Y, T> StreamCodec<B, T> composite(StreamCodec<? super B, X> x, Function<T, X> getX, StreamCodec<? super B, Y> y, Function<T, Y> getY, BiFunction<X, Y, T> make) {
        return of((buf, t) -> {
            x.encode(buf, getX.apply(t));
            y.encode(buf, getY.apply(t));
        }, buf -> make.apply(x.decode(buf), y.decode(buf)));
    }

    static <B extends FriendlyByteBuf, X, Y, Z, T> StreamCodec<B, T> composite(StreamCodec<? super B, X> x, Function<T, X> getX, StreamCodec<? super B, Y> y, Function<T, Y> getY,
            StreamCodec<? super B, Z> z, Function<T, Z> getZ, Three<X, Y, Z, T> make) {
        return of((buf, t) -> {
            x.encode(buf, getX.apply(t));
            y.encode(buf, getY.apply(t));
            z.encode(buf, getZ.apply(t));
        }, buf -> make.make(x.decode(buf), y.decode(buf), z.decode(buf)));
    }

    static <B extends FriendlyByteBuf, X, Y, Z, W, T> StreamCodec<B, T> composite(StreamCodec<? super B, X> x, Function<T, X> getX, StreamCodec<? super B, Y> y, Function<T, Y> getY,
            StreamCodec<? super B, Z> z, Function<T, Z> getZ, StreamCodec<? super B, W> w, Function<T, W> getW, Four<X, Y, Z, W, T> make) {
        return of((buf, t) -> {
            x.encode(buf, getX.apply(t));
            y.encode(buf, getY.apply(t));
            z.encode(buf, getZ.apply(t));
            w.encode(buf, getW.apply(t));
        }, buf -> make.make(x.decode(buf), y.decode(buf), z.decode(buf), w.decode(buf)));
    }

    static <B extends FriendlyByteBuf, X, Y, Z, W, V, T> StreamCodec<B, T> composite(StreamCodec<? super B, X> x, Function<T, X> getX, StreamCodec<? super B, Y> y, Function<T, Y> getY,
            StreamCodec<? super B, Z> z, Function<T, Z> getZ, StreamCodec<? super B, W> w, Function<T, W> getW, StreamCodec<? super B, V> v, Function<T, V> getV, Five<X, Y, Z, W, V, T> make) {
        return of((buf, t) -> {
            x.encode(buf, getX.apply(t));
            y.encode(buf, getY.apply(t));
            z.encode(buf, getZ.apply(t));
            w.encode(buf, getW.apply(t));
            v.encode(buf, getV.apply(t));
        }, buf -> make.make(x.decode(buf), y.decode(buf), z.decode(buf), w.decode(buf), v.decode(buf)));
    }
}
