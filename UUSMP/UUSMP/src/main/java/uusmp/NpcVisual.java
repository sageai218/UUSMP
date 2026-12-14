package uusmp;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.inventory.EntityEquipment;
import org.bukkit.inventory.ItemStack;

import java.lang.reflect.Method;

/**
 * The "body" of a bot. The real (invisible) mob does the thinking; this entity is what you see.
 * Tries a player-model Mannequin with a skin (Minecraft 1.21.9+), falls back to an armored ArmorStand.
 * Mannequin is accessed through reflection so a missing/changed API can never break the plugin.
 */
final class NpcVisual {
    private static boolean warned = false;

    private NpcVisual() {}

    static Entity spawn(Location loc, ArmyType t) {
        Entity e = null;
        try {
            e = mannequin(loc, t);
        } catch (Throwable ex) {
            if (!warned) {
                warned = true;
                Bukkit.getLogger().warning("[UUSMP] Mannequin bodies unavailable (" + ex + "), using armor stands.");
            }
        }
        if (e == null) e = stand(loc, t);
        return e;
    }

    private static Entity mannequin(Location loc, ArmyType t) throws Exception {
        Class<?> mq = Class.forName("org.bukkit.entity.Mannequin");
        Entity e = loc.getWorld().spawn(loc, mq.asSubclass(Entity.class));

        if (t.skin != null && !t.skin.isBlank()) {
            try {
                Class<?> rp = Class.forName("io.papermc.paper.datacomponent.item.ResolvableProfile");
                Method factory = rp.getMethod("resolvableProfile");
                Object builder = factory.invoke(null);
                Class<?> bt = factory.getReturnType();
                bt.getMethod("name", String.class).invoke(builder, t.skin);
                Object profile = bt.getMethod("build").invoke(builder);
                mq.getMethod("setProfile", rp).invoke(e, profile);
            } catch (Throwable ignored) { /* default skin */ }
        }
        try { // hide the "NPC" line under the name
            mq.getMethod("setDescription", Class.forName("net.kyori.adventure.text.Component")).invoke(e, new Object[]{null});
        } catch (Throwable ignored) {}

        e.setSilent(true);
        e.setGravity(false);
        e.setInvulnerable(false);
        e.setPersistent(true);
        e.setCustomNameVisible(false);
        equip(e, t);
        return e;
    }

    private static Entity stand(Location loc, ArmyType t) {
        ArmorStand as = loc.getWorld().spawn(loc, ArmorStand.class);
        as.setArms(true);
        as.setBasePlate(false);
        as.setSilent(true);
        as.setGravity(false);
        as.setPersistent(true);
        as.setInvulnerable(false);
        equip(as, t);
        return as;
    }

    private static void equip(Entity e, ArmyType t) {
        if (!(e instanceof LivingEntity le)) return;
        EntityEquipment eq = le.getEquipment();
        if (eq == null) return;
        if (t.helmet != null) eq.setHelmet(new ItemStack(t.helmet));
        if (t.chest != null) eq.setChestplate(new ItemStack(t.chest));
        if (t.legs != null) eq.setLeggings(new ItemStack(t.legs));
        if (t.boots != null) eq.setBoots(new ItemStack(t.boots));
        if (t.weapon != null) eq.setItemInMainHand(new ItemStack(t.weapon));
    }
}
