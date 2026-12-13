package uusmp;

import org.bukkit.entity.*;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.entity.EntityTargetLivingEntityEvent;
import org.bukkit.event.player.PlayerQuitEvent;

import java.util.UUID;

public class ArmyListener implements Listener {
    private final ArmyManager am;

    public ArmyListener(ArmyManager am) { this.am = am; }

    /** Soldiers never target their owner or their owner's other soldiers. */
    @EventHandler
    public void onTarget(EntityTargetLivingEntityEvent e) {
        UUID owner = am.ownerOf(e.getEntity());
        LivingEntity t = e.getTarget();
        if (owner == null || t == null) return;
        if (t.getUniqueId().equals(owner) || owner.equals(am.ownerOf(t))) e.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void onDamage(EntityDamageByEntityEvent e) {
        Entity damager = e.getDamager();
        if (damager instanceof Projectile pr && pr.getShooter() instanceof Entity sh) damager = sh;
        Entity victim = e.getEntity();
        UUID dOwner = am.ownerOf(damager), vOwner = am.ownerOf(victim);

        // no friendly fire (soldier -> owner / sibling, owner -> soldier)
        if (dOwner != null && (dOwner.equals(victim.getUniqueId()) || dOwner.equals(vOwner))) { e.setCancelled(true); return; }
        if (vOwner != null && damager.getUniqueId().equals(vOwner)) { e.setCancelled(true); return; }

        // soldiers defend / join their owner
        if (victim instanceof Player p && damager instanceof LivingEntity l) am.assist(p, l);
        if (damager instanceof Player p && victim instanceof LivingEntity l) am.assist(p, l);
    }

    @EventHandler
    public void onDeath(EntityDeathEvent e) {
        if (am.ownerOf(e.getEntity()) != null) { e.getDrops().clear(); e.setDroppedExp(0); }
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) { am.dismissAll(e.getPlayer().getUniqueId()); }
}
