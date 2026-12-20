package com.dreamcore.api;

import com.dreamcore.data.PlayerDreamData;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

import java.util.List;

/** What residue is for. Two upgrades touch the core, one is read by content mods. */
public enum DreamUpgrade {
    THIRD_SLOT("third_slot", 40, "第三条记忆槽", "A third memory slot"),
    DEEP_LUCIDITY("deep_lucidity", 30, "入梦清醒度 +2", "Two more lucidity in a run"),
    DREAM_MARGIN("dream_margin", 60, "梦蚀增长减半", "Erosion grows at half speed");

    private final String key;
    private final int cost;
    private final String zh;
    private final String en;

    DreamUpgrade(String key, int cost, String zh, String en) {
        this.key = key;
        this.cost = cost;
        this.zh = zh;
        this.en = en;
    }

    public String key() {
        return key;
    }

    public int cost() {
        return cost;
    }

    public String zh() {
        return zh;
    }

    public String en() {
        return en;
    }

    /** The upgrade's name in the client's language. */
    public Component displayName() {
        return Component.translatableWithFallback("dreamcore.upgrade." + key, zh);
    }

    public static DreamUpgrade byKey(String key) {
        for (DreamUpgrade upgrade : values()) {
            if (upgrade.key.equals(key)) {
                return upgrade;
            }
        }
        return null;
    }

    public static List<String> keys() {
        return List.of(THIRD_SLOT.key, DEEP_LUCIDITY.key, DREAM_MARGIN.key);
    }

    /** @return true when the purchase landed */
    public static boolean buy(ServerPlayer player, String key) {
        DreamUpgrade upgrade = byKey(key);
        if (upgrade == null) {
            return false;
        }
        PlayerDreamData data = PlayerDreamData.load(player);
        if (data.hasUnlock(upgrade.key)) {
            return false;
        }
        if (!data.spendResidue(upgrade.cost)) {
            return false;
        }
        data.unlock(upgrade.key);
        data.addJournal(List.of(Component.translatable("dreamcore.journal.upgrade", upgrade.displayName())));
        data.save(player);
        return true;
    }
}
