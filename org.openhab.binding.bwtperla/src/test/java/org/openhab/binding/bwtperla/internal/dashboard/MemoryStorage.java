package org.openhab.binding.bwtperla.internal.dashboard;

import java.util.Collection;
import java.util.TreeMap;

import org.eclipse.jdt.annotation.NonNullByDefault;
import org.eclipse.jdt.annotation.Nullable;
import org.openhab.core.storage.Storage;

/** Counts how often it is written to */
@NonNullByDefault
class MemoryStorage implements Storage<String> {
    final TreeMap<String, @Nullable String> map = new TreeMap<>();
    int written;

    @Override
    public @Nullable String put(String key, @Nullable String value) {
        written++;
        return map.put(key, value);
    }

    @Override
    public @Nullable String remove(String key) {
        return map.remove(key);
    }

    @Override
    public boolean containsKey(String key) {
        return map.containsKey(key);
    }

    @Override
    public @Nullable String get(String key) {
        return map.get(key);
    }

    @Override
    public Collection<String> getKeys() {
        return map.keySet();
    }

    @Override
    public Collection<@Nullable String> getValues() {
        return map.values();
    }
}
