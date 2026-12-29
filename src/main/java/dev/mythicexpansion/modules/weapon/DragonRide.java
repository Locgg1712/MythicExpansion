package dev.mythicexpansion.modules.weapon;

import dev.mythicexpansion.MythicExpansionPlugin;
import dev.mythicexpansion.core.integration.BetterModelBridge;
import dev.mythicexpansion.core.scheduler.SchedulerAdapter;
import org.bukkit.Location;
import org.bukkit.attribute.Attribute;
import org.bukkit.entity.Cow;
import org.bukkit.entity.Player;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.Vector;

/** Paper passenger physics, with a BetterModel visual anchored at the vehicle's feet. */
final class DragonRide {
    private final MythicExpansionPlugin plugin;
    private final Player rider;
    private final String cast;
    final String variable;
    final Cow body;
    private SchedulerAdapter.CancellableTask task;
    private int remaining;
    int secondsLeft() { return (remaining + 19) / 20; }
    private int launch = 6;
    boolean summoning = true;

    DragonRide(MythicExpansionPlugin plugin, Player rider, String variable, String cast, int duration) {
        this.plugin = plugin;
        this.rider = rider;
        this.variable = variable;
        this.cast = cast;
        remaining = Math.min(duration, 600);
        body = rider.getWorld().spawn(rider.getLocation(), Cow.class, mob -> {
            mob.setAdult();
            mob.setAgeLock(true);
            mob.setPersistent(false);
            mob.setSilent(true);
            mob.setInvulnerable(true);
            mob.setInvisible(true);
            mob.setAware(false);
            mob.setGravity(false);
            mob.setCollidable(false);
            mob.getAttribute(Attribute.SCALE).setBaseValue(1.72);
        });
    }

    boolean start(String model) {
        if (!body.isValid() || !clear(new Vector()) || !body.addPassenger(rider)) {
            body.remove();
            return false;
        }
        plugin.getBetterModelBridge().playInSlot(rider.getUniqueId(), "dragon",
                new BetterModelBridge.VfxRequest(model, "summon_roar", body.getLocation(), body,
                        remaining, .9f, false, 0, 0, 0, false, "SOUL_FIRE_FLAME"));
        task = plugin.getSchedulerAdapter().runGlobalRepeating(plugin, this::tick, 1, 1);
        return true;
    }

    private boolean clear(Vector delta) {
        // Include the passenger's head above the mob's normal collision box.
        var box = body.getBoundingBox().expandDirectional(0, 1.0, 0).shift(delta);
        return !body.wouldCollideUsing(box);
    }

    private void tick() {
        var engine = plugin.getWeaponSkillEngine();
        var id = rider.getUniqueId();
        if (!engine.ownsForm(id, variable, cast)) {
            engine.stopRide(id);
            return;
        }
        if (--remaining <= 0 || !body.isValid() || !rider.isOnline() || rider.getVehicle() != body) {
            engine.setFormRaw(id, variable, "NORMAL");
            return;
        }
        var input = rider.getCurrentInput();
        if (!input.isSneak() && !rider.isSneaking()) summoning = false;
        Location look = rider.getLocation();
        body.setRotation(look.getYaw(), 0);
        double forward = (input.isForward() ? 1 : 0) - (input.isBackward() ? 1 : 0);
        double side = (input.isRight() ? 1 : 0) - (input.isLeft() ? 1 : 0);
        Vector v = MxDashMechanic.computeVelocity(look.getYaw(), look.getPitch(), forward*.54,
                input.isJump() ? .34 : 0, side*.4, .60, true);
        if (launch > 0) {
            launch--;
            v.setY(.26);
        }
        if (!clear(v)) {
            if (clear(v.clone().setY(0))) v.setY(0);
            else v.setX(0).setZ(0);
            if (!clear(v)) v.zero();
        }
        body.setVelocity(v);
        body.setFallDistance(0);
        rider.setFallDistance(0);
    }

    void close() {
        if (task != null) task.cancel();
        plugin.getBetterModelBridge().closeSlot(rider.getUniqueId(), "dragon");
        plugin.getAuraEngine().removeAura(rider.getUniqueId(), "shadow_dragon_rider", false);
        body.remove();
        if (rider.isOnline() && !rider.isDead() && !rider.getAllowFlight() && !rider.isOnGround()) {
            rider.setFallDistance(0);
            rider.addPotionEffect(new PotionEffect(PotionEffectType.SLOW_FALLING, 80, 0, true, false));
        }
    }
}
