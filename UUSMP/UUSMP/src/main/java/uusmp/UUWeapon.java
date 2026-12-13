package uusmp;

import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.Plugin;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public enum UUWeapon {
    NULL_BLADE("\u00a78\u00a7lNull Blade", Material.NETHERITE_SWORD,
            List.of("\u00a77Hits inflict Wither + Blindness", "\u00a77Right-click: \u00a78Null Dash"),
            Material.NETHERITE_INGOT, 4, Material.NETHER_STAR, 1, Material.ECHO_SHARD, 4),
    CLOWN_HAMMER("\u00a7d\u00a7lClown's Hammer", Material.GOLDEN_AXE,
            List.of("\u00a77Hits launch enemies skyward", "\u00a77Right-click: \u00a7dHonk Slam"),
            Material.GOLD_BLOCK, 8, Material.FIREWORK_ROCKET, 16, Material.CAKE, 1),
    LAW_GAVEL("\u00a79\u00a7lLaw's Gavel", Material.IRON_AXE,
            List.of("\u00a77Hits mark the target (Glowing + Slow)", "\u00a77Right-click: \u00a79Judgement"),
            Material.IRON_BLOCK, 8, Material.DIAMOND, 8, Material.BELL, 1),
    VOID_SCYTHE("\u00a75\u00a7lVoid Scythe", Material.NETHERITE_HOE,
            List.of("\u00a77Hits heal you", "\u00a77Right-click: \u00a75Void Pull"),
            Material.NETHERITE_INGOT, 2, Material.ENDER_EYE, 8, Material.ECHO_SHARD, 4),
    ORBITAL_REMOTE("\u00a76\u00a7lOrbital Remote", Material.RECOVERY_COMPASS,
            List.of("\u00a77Right-click: fire all your active orbitals", "\u00a77at where you're looking"),
            Material.NETHER_STAR, 2, Material.REDSTONE_BLOCK, 8, Material.DIAMOND, 16);

    private static NamespacedKey KEY;

    public final String display;
    public final Material material;
    public final List<String> lore;
    public final Map<Material, Integer> cost = new LinkedHashMap<>();

    UUWeapon(String display, Material material, List<String> lore, Object... costPairs) {
        this.display = display;
        this.material = material;
        this.lore = lore;
        for (int i = 0; i + 1 < costPairs.length; i += 2) cost.put((Material) costPairs[i], (Integer) costPairs[i + 1]);
    }

    public static void init(Plugin p) { KEY = new NamespacedKey(p, "uu_weapon"); }

    public ItemStack create() {
        ItemStack it = new ItemStack(material);
        ItemMeta meta = it.getItemMeta();
        meta.setDisplayName(display);
        meta.setLore(lore);
        meta.setUnbreakable(true);
        meta.setEnchantmentGlintOverride(true);
        meta.getPersistentDataContainer().set(KEY, PersistentDataType.STRING, name());
        it.setItemMeta(meta);
        return it;
    }

    public static UUWeapon of(ItemStack it) {
        if (it == null || !it.hasItemMeta()) return null;
        String s = it.getItemMeta().getPersistentDataContainer().get(KEY, PersistentDataType.STRING);
        if (s == null) return null;
        try { return valueOf(s); } catch (IllegalArgumentException e) { return null; }
    }
}
