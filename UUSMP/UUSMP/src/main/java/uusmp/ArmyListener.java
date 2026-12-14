package uusmp;

import org.bukkit.Particle;
import org.bukkit.entity.*;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.*;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.world.EntitiesLoadEvent;

import java.util.UUID;

public class ArmyListener implements Listener {
    private final ArmyManager am;

    public ArmyListener(ArmyManager am) { this.am = am; }

    /** Bots only fight what they're told to (or whatever hits them). They never wander off to attack random players. */
    @EventHandler
    public void onTarget(EntityTargetLivingEntityEvent e) {
        UUID owner = am.ownerOf(e.getEntity());
        LivingEntity t = e.getTarget();
        if (owner == null || t == null) return;
        if (t.getUniqueId().equals(owner) || owner.equals(am.ownerOf(t)) || am.isVisual(t)) { e.setCancelled(true); return; }
        switch (e.getReason()) {
            case CUSTOM, TARGET_ATTACKED_ENTITY -> { }
            default -> e.setCancelled(true);
        }
    }

    /** Hits on a bot's visible body are passed to the real mob behind it. */
    @EventHandler(priority = EventPriority.LOW)
    public void onBodyDamage(EntityDamageEvent e) {
        Entity victim = e.getEntity();
        if (!am.isVisual(victim)) return;
        e.setCancelled(true);
        if (e instanceof EntityDamageByEntityEvent be) {
            Entity mob = am.linkedMob(victim);
            if (mob instanceof LivingEntity lm) lm.damage(be.getDamage(), be.getDamager());
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onDamage(EntityDamageByEntityEvent e) {
        Entity damager = e.getDamager();
        if (damager instanceof Projectile pr && pr.getShooter() instanceof Entity sh) damager = sh;
        Entity victim = e.getEntity();
        UUID dOwner = am.ownerOf(damager), vOwner = am.ownerOf(victim);

        if (dOwner != null && (dOwner.equals(victim.getUniqueId()) || dOwner.equals(vOwner))) { e.setCancelled(true); return; }
        if (vOwner != null && damager.getUniqueId().equals(vOwner)) { e.setCancelled(true); return; }

        if (victim instanceof Player p && damager instanceof LivingEntity l) am.assist(p, l);
        if (damager instanceof Player p && victim instanceof LivingEntity l) am.assist(p, l);
    }

    /** Animations on the visible body: swing when the bot hits, flinch when it's hurt. */
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onAnimate(EntityDamageByEntityEvent e) {
        Entity attacker = e.getDamager();
        if (am.ownerOf(attacker) != null && am.visualOf(attacker) instanceof LivingEntity lv) lv.swingMainHand();
        if (am.ownerOf(e.getEntity()) != null && am.visualOf(e.getEntity()) instanceof LivingEntity lv) lv.playHurtAnimation(0f);
    }

    @EventHandler
    public void onDeath(EntityDeathEvent e) {
        if (am.ownerOf(e.getEntity()) == null) return;
        e.getDrops().clear();
        e.setDroppedExp(0);
        e.getEntity().getWorld().spawnParticle(Particle.CLOUD, e.getEntity().getLocation().add(0, 1, 0), 25, 0.3, 0.8, 0.3, 0.03);
        am.removeVisual(e.getEntity().getUniqueId());
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) { am.dismissAll(e.getPlayer().getUniqueId()); }

    /** Cleans up bots left behind by a crash. */
    @EventHandler
    public void onEntitiesLoad(EntitiesLoadEvent e) {
        for (Entity en : e.getEntities()) if (am.isOrphan(en)) en.remove();
    }
}
