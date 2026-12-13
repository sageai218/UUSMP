package uusmp;

import net.kyori.adventure.text.Component;
import org.bukkit.*;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.Vector;

import java.util.HashMap;
import java.util.Map;

public class WeaponListener implements Listener {
    private final OrbitalManager orbitals;
    private final Map<String, Long> cd = new HashMap<>();

    public WeaponListener(OrbitalManager orbitals) { this.orbitals = orbitals; }

    private boolean ready(Player p, UUWeapon w, int sec) {
        String k = p.getUniqueId() + w.name();
        long now = System.currentTimeMillis();
        Long until = cd.get(k);
        if (until != null && until > now) {
            p.sendActionBar(Component.text("Ability recharging: " + ((until - now) / 1000 + 1) + "s"));
            return false;
        }
        cd.put(k, now + sec * 1000L);
        return true;
    }

    // ---------- on hit ----------
    @EventHandler(ignoreCancelled = true)
    public void onHit(EntityDamageByEntityEvent e) {
        if (!(e.getDamager() instanceof Player p) || !(e.getEntity() instanceof LivingEntity v)) return;
        UUWeapon w = UUWeapon.of(p.getInventory().getItemInMainHand());
        if (w == null) return;
        Location c = v.getLocation().add(0, 1, 0);
        switch (w) {
            case NULL_BLADE -> {
                v.addPotionEffect(new PotionEffect(PotionEffectType.WITHER, 100, 1));
                v.addPotionEffect(new PotionEffect(PotionEffectType.BLINDNESS, 60, 0));
                v.getWorld().spawnParticle(Particle.SQUID_INK, c, 20, 0.3, 0.5, 0.3, 0.02);
            }
            case CLOWN_HAMMER -> {
                v.setVelocity(v.getVelocity().add(new Vector(0, 1.1, 0)));
                v.addPotionEffect(new PotionEffect(PotionEffectType.NAUSEA, 100, 0));
                v.getWorld().spawnParticle(Particle.EXPLOSION, c, 1);
                v.getWorld().playSound(c, Sound.ENTITY_FIREWORK_ROCKET_BLAST, 1f, 1.4f);
            }
            case LAW_GAVEL -> {
                v.addPotionEffect(new PotionEffect(PotionEffectType.GLOWING, 200, 0));
                v.addPotionEffect(new PotionEffect(PotionEffectType.SLOWNESS, 80, 2));
                v.getWorld().playSound(c, Sound.BLOCK_ANVIL_LAND, 0.7f, 1.5f);
            }
            case VOID_SCYTHE -> {
                AttributeInstance mh = p.getAttribute(Attribute.MAX_HEALTH);
                double max = mh == null ? 20 : mh.getValue();
                p.setHealth(Math.min(max, p.getHealth() + e.getFinalDamage() * 0.35));
                v.getWorld().spawnParticle(Particle.PORTAL, c, 25, 0.3, 0.5, 0.3, 0.5);
            }
            default -> {}
        }
    }

    // ---------- right-click abilities ----------
    @EventHandler
    public void onUse(PlayerInteractEvent e) {
        if (e.getHand() != EquipmentSlot.HAND || !e.getAction().isRightClick()) return;
        Player p = e.getPlayer();
        UUWeapon w = UUWeapon.of(p.getInventory().getItemInMainHand());
        if (w == null) return;
        e.setCancelled(true);
        World world = p.getWorld();
        Location loc = p.getLocation();
        switch (w) {
            case NULL_BLADE -> {
                if (!ready(p, w, 6)) return;
                p.setVelocity(loc.getDirection().multiply(2.2).setY(0.3));
                world.spawnParticle(Particle.SQUID_INK, loc.add(0, 1, 0), 40, 0.4, 0.6, 0.4, 0.05);
                world.playSound(loc, Sound.ENTITY_PHANTOM_SWOOP, 1f, 0.6f);
            }
            case CLOWN_HAMMER -> {
                if (!ready(p, w, 8)) return;
                for (LivingEntity le : orbitals.enemies(p, loc, 6)) {
                    le.setVelocity(le.getVelocity().add(new Vector(0, 1.2, 0)));
                    le.damage(4, p);
                }
                world.spawnParticle(Particle.EXPLOSION, loc, 3, 2, 0.2, 2, 0);
                world.playSound(loc, Sound.ENTITY_FIREWORK_ROCKET_LARGE_BLAST, 1.5f, 0.8f);
            }
            case LAW_GAVEL -> {
                if (!ready(p, w, 15)) return;
                for (LivingEntity le : orbitals.enemies(p, loc, 8)) {
                    world.strikeLightningEffect(le.getLocation());
                    le.damage(6, p);
                    le.addPotionEffect(new PotionEffect(PotionEffectType.SLOWNESS, 100, 4));
                    le.addPotionEffect(new PotionEffect(PotionEffectType.WEAKNESS, 200, 1));
                }
                world.playSound(loc, Sound.BLOCK_BELL_USE, 2f, 0.6f);
            }
            case VOID_SCYTHE -> {
                if (!ready(p, w, 10)) return;
                for (LivingEntity le : orbitals.enemies(p, loc, 10)) {
                    Vector pull = loc.toVector().subtract(le.getLocation().toVector()).normalize().multiply(1.4).setY(0.4);
                    le.setVelocity(pull);
                }
                world.spawnParticle(Particle.REVERSE_PORTAL, loc.add(0, 1, 0), 80, 3, 1, 3, 0.2);
                world.playSound(loc, Sound.ENTITY_ENDERMAN_TELEPORT, 1f, 0.4f);
            }
            case ORBITAL_REMOTE -> orbitals.fireAll(p);
        }
    }
}
