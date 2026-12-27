package mezz.jei.common.search;

import mezz.jei.api.search.ISearchStorage;
import mezz.jei.api.search.ISearchStorageBuilder;
import mezz.jei.api.search.ISearchStorageBuilderFactory;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;

/**
 * JEI's search under the name its other classes know, without the search library: VEXI has its own search, so this is only for a mod that asks JEI for one. Goes through all the words, one after the other.
 */
public class LuceneSearchStorageBuilder<T> implements ISearchStorageBuilder<T> {
    public static final ISearchStorageBuilderFactory FACTORY = new ISearchStorageBuilderFactory() {
        @Override
        public <T> ISearchStorageBuilder<T> create() {
            return new LuceneSearchStorageBuilder<>();
        }

        @Override
        public boolean supportsDeletion() {
            return true;
        }
    };

    private final Words<T> words = new Words<>();
    private boolean built;

    @Override
    public void put(String key, T value) {
        checkNotBuilt();
        words.put(key, value);
    }

    @Override
    public ISearchStorage<T> build() {
        checkNotBuilt();
        built = true;
        return words;
    }

    private void checkNotBuilt() {
        if (built) throw new IllegalStateException("Search storage has already been built");
    }

    private static final class Words<T> implements ISearchStorage<T> {
        private final List<String> keys = new ArrayList<>();
        private final List<T> values = new ArrayList<>();

        @Override
        public void getSearchResults(String token, Consumer<Collection<T>> to) {
            if (token.isEmpty()) return;
            Set<T> found = Collections.newSetFromMap(new IdentityHashMap<>());
            for (int i = 0; i < keys.size(); i++) if (keys.get(i).contains(token)) found.add(values.get(i));
            if (!found.isEmpty()) to.accept(found);
        }

        @Override
        public void getAllElements(Consumer<Collection<T>> to) {
            Set<T> all = Collections.newSetFromMap(new IdentityHashMap<>());
            all.addAll(values);
            if (!all.isEmpty()) to.accept(all);
        }

        @Override
        public void put(String key, T value) {
            keys.add(key);
            values.add(value);
        }

        @Override
        public boolean supportsDeletion() {
            return true;
        }

        @Override
        public boolean removeAll(Collection<T> gone) {
            Set<T> these = Collections.newSetFromMap(new IdentityHashMap<>());
            these.addAll(gone);
            int to = 0;
            for (int i = 0; i < values.size(); i++) if (!these.contains(values.get(i))) {
                keys.set(to, keys.get(i));
                values.set(to++, values.get(i));
            }
            keys.subList(to, keys.size()).clear();
            values.subList(to, values.size()).clear();
            return true;
        }

        @Override
        public String statistics() {
            return keys.size() + " words";
        }
    }
}
