package com.pda.uhfdemo.utils;

import com.pda.uhfdemo.entity.BindInfo;
import com.tencent.mmkv.MMKV;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

public final class BindingStore {
    private static final String PREFIX = "rfid_bind_";
    private static final String META_TID_PREFIX = "rfid_meta_bind_tid_";
    private static final String META_TIME_PREFIX = "rfid_meta_bind_time_";
    private static final MMKV STORE = MMKV.defaultMMKV();

    private BindingStore() {
    }

    public static synchronized Map<String, String> load() {
        LinkedHashMap<String, String> bindings = new LinkedHashMap<>();
        String[] keys = STORE.allKeys();
        if (keys == null) {
            return bindings;
        }

        for (String key : keys) {
            if (key.startsWith(PREFIX)) {
                String id = key.substring(PREFIX.length());
                String name = STORE.decodeString(key, null);
                if (!id.isEmpty() && name != null) {
                    bindings.put(id, name);
                }
            }
        }
        for (String key : keys) {
            if (!key.startsWith(PREFIX) && isLegacyTagId(key) && !bindings.containsKey(key)) {
                String name = STORE.decodeString(key, null);
                if (name != null) {
                    bindings.put(key, name);
                    STORE.encode(PREFIX + key, name);
                }
            }
        }
        return bindings;
    }

    public static synchronized boolean contains(String id) {
        return id != null && load().containsKey(id);
    }

    public static synchronized boolean save(String id, String name) {
        return save(id, name, null);
    }

    public static synchronized boolean save(String id, String name, String tid) {
        if (id == null || id.isEmpty() || name == null || contains(id)) {
            return false;
        }
        return saveNew(id, name, tid);
    }

    private static boolean saveNew(String id, String name, String tid) {
        long boundAt = System.currentTimeMillis();
        if (!STORE.encode(META_TIME_PREFIX + id, boundAt)) {
            return false;
        }
        if (tid != null && !STORE.encode(META_TID_PREFIX + id, tid)) {
            STORE.remove(META_TIME_PREFIX + id);
            return false;
        }
        if (!STORE.encode(PREFIX + id, name)) {
            STORE.remove(META_TIME_PREFIX + id);
            STORE.remove(META_TID_PREFIX + id);
            return false;
        }
        return true;
    }

    public static synchronized boolean update(String id, String name) {
        if (id == null || id.isEmpty() || name == null || !contains(id)) {
            return false;
        }
        return STORE.encode(PREFIX + id, name);
    }

    public static synchronized ImportSummary importBindings(List<BindInfo> records) {
        Set<String> importedIds = new HashSet<>();
        Set<String> existingIds = new HashSet<>(load().keySet());
        List<String> savedIds = new ArrayList<>();
        int duplicates = 0;
        for (BindInfo record : records) {
            if (record == null || record.getEpc() == null || record.getEpc().isEmpty()
                    || record.getName() == null || record.getName().isEmpty()) {
                throw new IllegalArgumentException("CSV records must include EPC and goods values.");
            }
            String id = record.getEpc();
            if (!importedIds.add(id) || existingIds.contains(id)) {
                duplicates++;
                continue;
            }
            if (!saveNew(id, record.getName(), null)) {
                for (String savedId : savedIds) {
                    delete(savedId);
                }
                throw new IllegalStateException("Could not save imported bindings.");
            }
            savedIds.add(id);
        }
        return new ImportSummary(savedIds.size(), duplicates);
    }

    public static final class ImportSummary {
        private final int importedCount;
        private final int duplicateCount;

        private ImportSummary(int importedCount, int duplicateCount) {
            this.importedCount = importedCount;
            this.duplicateCount = duplicateCount;
        }

        public int getImportedCount() {
            return importedCount;
        }

        public int getDuplicateCount() {
            return duplicateCount;
        }
    }

    public static synchronized boolean delete(String id) {
        if (id == null || id.isEmpty() || !contains(id)) {
            return false;
        }
        STORE.remove(PREFIX + id);
        STORE.remove(META_TID_PREFIX + id);
        STORE.remove(META_TIME_PREFIX + id);
        if (isLegacyTagId(id)) {
            STORE.remove(id);
        }
        return !STORE.containsKey(PREFIX + id)
                && !STORE.containsKey(META_TID_PREFIX + id)
                && !STORE.containsKey(META_TIME_PREFIX + id)
                && (!isLegacyTagId(id) || !STORE.containsKey(id));
    }

    public static synchronized boolean removeAll() {
        String[] keys = STORE.allKeys();
        if (keys == null) {
            return true;
        }
        for (String key : keys) {
            if (key.startsWith(PREFIX) || key.startsWith(META_TID_PREFIX)
                    || key.startsWith(META_TIME_PREFIX) || isLegacyTagId(key)) {
                STORE.remove(key);
                if (STORE.containsKey(key)) {
                    return false;
                }
            }
        }
        return true;
    }

    public static synchronized List<BindInfo> loadBindInfo() {
        List<BindInfo> result = new ArrayList<>();
        for (Map.Entry<String, String> entry : load().entrySet()) {
            String id = entry.getKey();
            String tid = STORE.decodeString(META_TID_PREFIX + id, null);
            long boundAt = STORE.decodeLong(META_TIME_PREFIX + id, 0L);
            result.add(new BindInfo(id, entry.getValue(), tid, boundAt));
        }
        return result;
    }

    private static boolean isLegacyTagId(String key) {
        if (key.isEmpty()) {
            return false;
        }
        for (int i = 0; i < key.length(); i++) {
            char character = key.charAt(i);
            if (!((character >= '0' && character <= '9')
                    || (character >= 'a' && character <= 'f')
                    || (character >= 'A' && character <= 'F'))) {
                return false;
            }
        }
        return true;
    }
}
