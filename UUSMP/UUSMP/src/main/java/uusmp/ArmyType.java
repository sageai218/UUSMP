package uusmp;

import org.bukkit.ChatColor;
import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.Mob;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** One army definition, loaded from config.yml. */
public class ArmyType {
    public final String id, display;
    public final ChatColor color;
    public final EntityType mob;
    public final Material helmet, chest, legs, boots, weapon;
    public final double health, damage, speed;
    public final List<String> gifts, names;
    public final String skin, summon;

    private ArmyType(String id, ConfigurationSection s) {
        this.id = id;
        this.display = s.getString("display", id);
        ChatColor c = ChatColor.GRAY;
        try { c = ChatColor.valueOf(s.getString("color", "GRAY").toUpperCase()); } catch (IllegalArgumentException ignored) {}
        this.color = c;
        EntityType t = EntityType.VINDICATOR;
        try {
            EntityType parsed = EntityType.valueOf(s.getString("mob", "VINDICATOR").toUpperCase());
            Class<?> cls = parsed.getEntityClass();
            if (cls != null && Mob.class.isAssignableFrom(cls)) t = parsed;
        } catch (IllegalArgumentException ignored) {}
        this.mob = t;
        this.helmet = mat(s.getString("helmet"));
        this.chest = mat(s.getString("chestplate"));
        this.legs = mat(s.getString("leggings"));
        this.boots = mat(s.getString("boots"));
        this.weapon = mat(s.getString("weapon"));
        this.health = s.getDouble("health", 30);
        this.damage = s.getDouble("damage", 6);
        this.speed = s.getDouble("speed", 0.3);
        this.gifts = s.getStringList("gifts");
        this.names = s.getStringList("names");
        this.skin = s.getString("skin", "");
        this.summon = s.getString("summon", "appear").toLowerCase();
    }

    private static Material mat(String n) {
        return n == null ? null : Material.matchMaterial(n);
    }

    public static Map<String, ArmyType> loadAll(ConfigurationSection armies) {
        Map<String, ArmyType> out = new LinkedHashMap<>();
        for (String key : armies.getKeys(false)) {
            ConfigurationSection s = armies.getConfigurationSection(key);
            if (s != null) out.put(key.toLowerCase(), new ArmyType(key.toLowerCase(), s));
        }
        return out;
    }
}
