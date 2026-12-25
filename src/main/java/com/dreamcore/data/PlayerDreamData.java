package com.dreamcore.data;

import com.dreamcore.api.DreamTuning;
import com.dreamcore.config.DreamConfig;
import com.dreamcore.registry.MemoryRegistry;
import com.dreamcore.content.Affinity;
import com.dreamcore.content.MemoryTag;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * Everything a player carries between nights: memory library, residue, drowsiness, journal.
 * Stored in the player's persistent data, so death and dimension changes never touch the inventory.
 *
 * <p>One instance per online player is cached for the lifetime of that session: awards arrive from a
 * dozen different event hooks, and reading the whole compound tag back every time lost updates made
 * by a hook that ran earlier in the same tick, besides costing an NBT round trip per tick for the
 * drowsiness clock. The cache is dropped on login, logout, respawn and server stop.
 */
public final class PlayerDreamData {
    public static final String ROOT = "dreamcore";
    /** Ticks in one Minecraft day; the unit every "per day" counter is expressed in. */
    public static final long TICKS_PER_DAY = 24000L;
    /** Plenty for one coordinate per knowledge entry; the cap only stops a runaway script. */
    private static final int MAX_LEADS = 32;
    /** Bumped whenever the stored layout changes; a value below this is migrated on read. */
    public static final int SCHEMA_VERSION = 1;
    private static final Map<UUID, PlayerDreamData> CACHE = new HashMap<>();

    private final Map<String, Integer> memories = new LinkedHashMap<>();
    private final List<Component> journal = new ArrayList<>();
    private final Set<String> unlocks = new LinkedHashSet<>();
    /** Reaction pair keys this player has solved in a deep dream; the codex reads these. */
    private final Set<String> knowledge = new LinkedHashSet<>();
    private int residue;
    /** Shards of half-remembered nights; enough of them assemble into one whole memory. */
    private int shards;
    private int drowsiness;
    private long lastDreamDay = -1;
    private int sleepStreak;
    /**
     * Places a dream pointed at. A coordinate is knowledge only if it names somewhere real, so the
     * resolved position is kept here and the codex, {@code /dream lead} and the arrival check all read
     * this one list.
     */
    private final List<Lead> leads = new ArrayList<>();
    /** Intel the dream has not finished telling: each one is worth a question about the library. */
    private int questions;
    /** What generation of the stored layout this library is written as. */
    private int schemaVersion = SCHEMA_VERSION;

    /**
     * A place the waking world can be walked to.
     *
     * @param key       reaction pair key that produced it; also the codex row it belongs to
     * @param dimension dimension id the position is in
     * @param label     translation key naming the thing that was found, or blank when unnamed
     * @param visited   true once the player has actually stood there
     */
    public record Lead(String key, String dimension, int x, int y, int z, String label, boolean visited) {

        public Lead {
            label = label == null ? "" : label;
        }

        public Lead asVisited() {
            return new Lead(key, dimension, x, y, z, label, true);
        }

        public boolean inDimension(String other) {
            return dimension != null && dimension.equals(other);
        }
    }

    /** Which day a raw {@code getDayTime()} value belongs to. */
    public static long dayOf(long dayTime) {
        return dayTime / TICKS_PER_DAY;
    }

    /** Position inside the current day, in ticks (0 = dawn). */
    public static long timeOfDay(long dayTime) {
        return dayTime % TICKS_PER_DAY;
    }

    /** The live library for this session, read from the player's persistent data on first use. */
    public static PlayerDreamData load(ServerPlayer player) {
        return CACHE.computeIfAbsent(player.getUUID(), id -> read(player));
    }

    /**
     * The compound the library lives in: the {@code PlayerPersisted} child of the player's persistent
     * data. Vanilla only carries that one child into the respawned entity
     * ({@code ServerPlayer#restoreFrom}), so a library stored directly under the root is erased by any
     * death that happens before the cache has been written back.
     */
    private static CompoundTag bank(ServerPlayer player) {
        CompoundTag data = player.getPersistentData();
        if (data.contains(Player.PERSISTED_NBT_TAG, Tag.TAG_COMPOUND)) {
            return data.getCompound(Player.PERSISTED_NBT_TAG);
        }
        CompoundTag bank = new CompoundTag();
        data.put(Player.PERSISTED_NBT_TAG, bank);
        return bank;
    }

    private static PlayerDreamData read(ServerPlayer player) {
        CompoundTag bank = bank(player);
        CompoundTag root = bank.getCompound(ROOT);
        if (root.isEmpty()) {
            // Worlds written before the library moved under PlayerPersisted keep their progress.
            CompoundTag legacy = player.getPersistentData().getCompound(ROOT);
            if (legacy.isEmpty()) {
                return new PlayerDreamData();
            }
            bank.put(ROOT, legacy.copy());
            player.getPersistentData().remove(ROOT);
            root = bank.getCompound(ROOT);
        }
        return decode(root, player.registryAccess());
    }

    /**
     * One stored journal line. Worlds written before the log kept components hold finished sentences;
     * a component is always a JSON object or string, so anything else is shown exactly as it was saved.
     */
    private static Component readLine(String stored, HolderLookup.Provider registries) {
        if (stored == null || stored.isBlank()) {
            return Component.empty();
        }
        if (!stored.startsWith("{") && !stored.startsWith("\"")) {
            return Component.literal(stored);
        }
        try {
            return Component.Serializer.fromJson(stored, registries);
        } catch (RuntimeException e) {
            return Component.literal(stored);
        }
    }

    /** Reads a library out of the compound it is stored in; separated so the format can be tested. */
    static PlayerDreamData decode(CompoundTag root, HolderLookup.Provider registries) {
        PlayerDreamData data = new PlayerDreamData();
        // Absent means a save from before the stamp existed: its layout is the current one.
        int schema = root.getInt("schemaVersion");
        data.schemaVersion = schema > 0 ? schema : SCHEMA_VERSION;
        data.residue = root.getInt("residue");
        data.drowsiness = root.getInt("drowsiness");
        // Absent means never dreamed: day 0 is a real day and must not read as "no night yet".
        data.lastDreamDay = root.contains("lastDreamDay", Tag.TAG_LONG) ? root.getLong("lastDreamDay") : -1L;
        data.sleepStreak = root.getInt("sleepStreak");
        CompoundTag mem = root.getCompound("memories");
        // Kept even when the content mod that registered them is gone for a session: dropping them
        // here would erase the player's library the first time they load a world without that mod.
        for (String key : mem.getAllKeys()) {
            data.memories.put(key, mem.getInt(key));
        }
        ListTag log = root.getList("journal", Tag.TAG_STRING);
        for (int i = 0; i < log.size(); i++) {
            // The log keeps components, not sentences: a night written in one language still reads
            // back in whichever language the player is using now.
            data.journal.add(readLine(log.getString(i), registries));
        }
        ListTag unlocked = root.getList("unlocks", Tag.TAG_STRING);
        for (int i = 0; i < unlocked.size(); i++) {
            data.unlocks.add(unlocked.getString(i));
        }
        data.shards = Math.max(0, root.getInt("shards"));
        ListTag known = root.getList("knowledge", Tag.TAG_STRING);
        for (int i = 0; i < known.size(); i++) {
            data.knowledge.add(known.getString(i));
        }
        data.questions = Math.max(0, root.getInt("questions"));
        ListTag places = root.getList("leads", Tag.TAG_COMPOUND);
        for (int i = 0; i < places.size(); i++) {
            CompoundTag place = places.getCompound(i);
            String key = place.getString("key");
            if (key.isBlank()) {
                continue;
            }
            data.putLead(new Lead(key, place.getString("dim"), place.getInt("x"), place.getInt("y"),
                    place.getInt("z"), place.getString("label"), place.getBoolean("visited")));
        }
        return data;
    }

    public void save(ServerPlayer player) {
        write(player);
        CACHE.put(player.getUUID(), this);
    }

    private void write(ServerPlayer player) {
        bank(player).put(ROOT, encode(player.registryAccess()));
        // A copy left at the old location would come back to life on the next read after a death.
        player.getPersistentData().remove(ROOT);
    }

    /** Writes this library into a fresh compound; the inverse of {@link #decode}. */
    CompoundTag encode(HolderLookup.Provider registries) {
        CompoundTag root = new CompoundTag();
        root.putInt("schemaVersion", schemaVersion);
        root.putInt("residue", residue);
        root.putInt("drowsiness", drowsiness);
        root.putLong("lastDreamDay", lastDreamDay);
        root.putInt("sleepStreak", sleepStreak);
        CompoundTag mem = new CompoundTag();
        memories.forEach(mem::putInt);
        root.put("memories", mem);
        ListTag log = new ListTag();
        journal.forEach(line -> log.add(StringTag.valueOf(Component.Serializer.toJson(line, registries))));
        root.put("journal", log);
        ListTag unlocked = new ListTag();
        unlocks.forEach(key -> unlocked.add(StringTag.valueOf(key)));
        root.put("unlocks", unlocked);
        root.putInt("shards", shards);
        ListTag known = new ListTag();
        knowledge.forEach(key -> known.add(StringTag.valueOf(key)));
        root.put("knowledge", known);
        root.putInt("questions", questions);
        ListTag places = new ListTag();
        for (Lead lead : leads) {
            CompoundTag place = new CompoundTag();
            place.putString("key", lead.key());
            place.putString("dim", lead.dimension() == null ? "" : lead.dimension());
            place.putInt("x", lead.x());
            place.putInt("y", lead.y());
            place.putInt("z", lead.z());
            place.putString("label", lead.label());
            place.putBoolean("visited", lead.visited());
            places.add(place);
        }
        root.put("leads", places);
        return root;
    }

    public int schemaVersion() {
        return schemaVersion;
    }

    /** Forgets every night this player ever had: memory cache, current tag and the legacy location. */
    public static void reset(ServerPlayer player) {
        CACHE.remove(player.getUUID());
        CompoundTag data = player.getPersistentData();
        if (data.contains(Player.PERSISTED_NBT_TAG, Tag.TAG_COMPOUND)) {
            data.getCompound(Player.PERSISTED_NBT_TAG).remove(ROOT);
        }
        data.remove(ROOT);
    }

    /** Writes the cached library back and forgets it, so the next read comes from disk. */
    public static void invalidate(ServerPlayer player) {
        PlayerDreamData cached = CACHE.remove(player.getUUID());
        if (cached != null) {
            cached.write(player);
        }
    }

    /** Writes every cached library back, for a server that is shutting down. */
    public static void flushAll(net.minecraft.server.MinecraftServer server) {
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            invalidate(player);
        }
    }

    public static void clearCache() {
        CACHE.clear();
    }

    /** @return true if this memory is new to the player */
    public boolean remember(String id) {
        if (!MemoryRegistry.has(id)) {
            return false;
        }
        return memories.putIfAbsent(id, 0) == null;
    }

    public boolean knows(String id) {
        return memories.containsKey(id);
    }

    /** Every id this player has already collected, for hints that must not point at owned material. */
    public Set<String> known() {
        return Set.copyOf(memories.keySet());
    }

    public int uses(String id) {
        return memories.getOrDefault(id, 0);
    }

    /** Fresh memories stay strong; one you dream about every night thins out. */
    public int effectiveStrength(MemoryTag tag, double decay) {
        double decayed = tag.strength() * Math.pow(decay, uses(tag.id()));
        return Math.max(1, (int) Math.round(decayed));
    }

    public int effectiveStrength(MemoryTag tag, DreamTuning tuning) {
        return effectiveStrength(tag, tuning.freshnessDecay());
    }

    public void markUsed(String id) {
        memories.computeIfPresent(id, (k, v) -> v + 1);
    }

    /** Strongest material first; ties go to the memory dreamed about least. */
    public List<MemoryTag> topMemories(int limit, DreamTuning tuning) {
        return topMemories(limit, tuning, null);
    }

    /**
     * Strongest material first, except that a lure at the pillow pulls its own family to the front:
     * the offering decides what the night is about before strength gets a say.
     */
    public List<MemoryTag> topMemories(int limit, DreamTuning tuning, Affinity preferred) {
        List<MemoryTag> tags = new ArrayList<>();
        for (String id : memories.keySet()) {
            MemoryTag tag = MemoryRegistry.get(id);
            if (tag != null) {
                tags.add(tag);
            }
        }
        tags.sort(Comparator
                .comparingInt((MemoryTag tag) -> preferred != null && tag.affinity() == preferred ? 0 : 1)
                .thenComparing(Comparator.comparingInt((MemoryTag tag) -> effectiveStrength(tag, tuning)).reversed())
                .thenComparingInt(tag -> uses(tag.id()))
                .thenComparing(MemoryTag::id));
        return tags.subList(0, Math.min(limit, tags.size()));
    }

    public List<MemoryTag> allMemories() {
        return topMemories(memories.size(), DreamTuning.DEFAULT);
    }

    /** The whole library in the order the configured freshness rule would pick it. */
    public List<MemoryTag> allMemories(DreamTuning tuning) {
        return topMemories(memories.size(), tuning);
    }

    public int residue() {
        return residue;
    }

    public void addResidue(int amount) {
        residue = Math.max(0, residue + amount);
    }

    public int drowsiness() {
        return drowsiness;
    }

    public void addDrowsiness(int amount, int max) {
        drowsiness = Math.max(0, Math.min(max, drowsiness + amount));
    }

    public long lastDreamDay() {
        return lastDreamDay;
    }

    public void noteDream(long day, boolean deep, int deepCost, int napCost) {
        if (lastDreamDay == day - 1) {
            sleepStreak++;
        } else if (lastDreamDay != day) {
            sleepStreak = 1;
        }
        lastDreamDay = day;
        drowsiness = Math.max(0, drowsiness - (deep ? deepCost : napCost));
    }

    public int sleepStreak() {
        return sleepStreak;
    }

    /**
     * Whether the drowsiness this player has actually pays for a deep night.
     *
     * <p>One place decides this, so the picker's lock, the bed's own choice and the server's check of
     * the picker's answer can never disagree.
     */
    public boolean canDreamDeep() {
        return !DreamConfig.drowsinessEnabled() || drowsiness >= DreamConfig.deepSleepThreshold();
    }

    public void addJournal(List<Component> lines) {
        for (Component line : lines) {
            if (line != null && !line.getString().isBlank()) {
                journal.add(line);
            }
        }
        int cap = DreamConfig.journalCap();
        while (journal.size() > cap) {
            journal.remove(0);
        }
    }

    public List<Component> journal() {
        return List.copyOf(journal);
    }

    public boolean hasUnlock(String key) {
        return unlocks.contains(key);
    }

    public void unlock(String key) {
        unlocks.add(key);
    }

    public java.util.Set<String> unlocks() {
        return java.util.Set.copyOf(unlocks);
    }

    /** Extra memory slots bought with residue. */
    public int slotBonus() {
        return unlocks.contains("third_slot") ? 1 : 0;
    }

    public int shards() {
        return shards;
    }

    public void addShards(int amount) {
        shards = Math.max(0, shards + amount);
    }

    /** @return true when the shards were there to take */
    public boolean takeShards(int amount) {
        if (shards < amount) {
            return false;
        }
        shards -= amount;
        return true;
    }

    /** Every reaction pair this player has solved. */
    public Set<String> knowledge() {
        return Set.copyOf(knowledge);
    }

    public boolean knowsKnowledge(String pairKey) {
        return pairKey != null && knowledge.contains(pairKey);
    }

    /** @return true when this knowledge is new; a repeated night does not count twice */
    public boolean learn(String pairKey) {
        return pairKey != null && knowledge.add(pairKey);
    }

    public boolean spendResidue(int cost) {
        if (residue < cost) {
            return false;
        }
        residue -= cost;
        return true;
    }

    /** Every place a dream has pointed at, oldest first. */
    public List<Lead> leads() {
        return List.copyOf(leads);
    }

    public Optional<Lead> lead(String key) {
        if (key == null) {
            return Optional.empty();
        }
        return leads.stream().filter(lead -> lead.key().equals(key)).findFirst();
    }

    /** Records where a coordinate actually is; a second answer for the same knowledge replaces it. */
    public void putLead(Lead lead) {
        if (lead == null || lead.key() == null || lead.key().isBlank()) {
            return;
        }
        leads.removeIf(existing -> existing.key().equals(lead.key()));
        leads.add(lead);
        while (leads.size() > MAX_LEADS) {
            leads.remove(0);
        }
    }

    /** @return true when this lead had not been reached before */
    public boolean visitLead(String key) {
        for (int i = 0; i < leads.size(); i++) {
            Lead lead = leads.get(i);
            if (lead.key().equals(key) && !lead.visited()) {
                leads.set(i, lead.asVisited());
                return true;
            }
        }
        return false;
    }

    /** Intel not yet turned into an answer. */
    public int questions() {
        return questions;
    }

    public void addQuestions(int amount) {
        questions = Math.max(0, questions + amount);
    }

    /** @return true when a question was there to spend */
    public boolean spendQuestion() {
        if (questions <= 0) {
            return false;
        }
        questions--;
        return true;
    }
}
