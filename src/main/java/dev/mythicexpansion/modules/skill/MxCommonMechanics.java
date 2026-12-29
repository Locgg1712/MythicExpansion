package dev.mythicexpansion.modules.skill;

import dev.mythicexpansion.core.integration.SyncMechanic;
import dev.mythicexpansion.core.integration.MythicMobsContextBuilder;
import dev.mythicexpansion.modules.variable.VariableContext;
import dev.mythicexpansion.modules.variable.VariableResolver;
import io.lumine.mythic.api.adapters.AbstractEntity;
import io.lumine.mythic.api.adapters.AbstractLocation;
import io.lumine.mythic.api.config.MythicLineConfig;
import io.lumine.mythic.api.skills.INoTargetSkill;
import io.lumine.mythic.api.skills.ITargetedEntitySkill;
import io.lumine.mythic.api.skills.ITargetedLocationSkill;
import io.lumine.mythic.api.skills.SkillMetadata;
import io.lumine.mythic.api.skills.SkillResult;
import io.lumine.mythic.api.skills.ThreadSafetyLevel;
import io.lumine.mythic.bukkit.BukkitAdapter;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.Registry;
import org.bukkit.Sound;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.plugin.Plugin;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.Vector;

import java.util.Locale;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Function;
import java.util.logging.Logger;
import java.util.regex.Pattern;

/**
 * Dedicated common math/origin-aware mechanics eliminating boilerplate {@code mxExec} wrappers
 * for the 6 most frequent MythicMobs skill actions:
 * {@code mxHeal}, {@code mxPotion}, {@code mxParticle}, {@code mxSound}, {@code mxTeleport}, {@code mxVelocity}.
 */
public final class MxCommonMechanics {

    private static final String DEFAULT_SOUND_PATH = "entity.experience_orb.pickup";
    private static final Pattern SOUND_NAMESPACE_PATTERN = Pattern.compile("^[a-z0-9._-]+$");
    private static final Pattern SOUND_PATH_PATTERN = Pattern.compile("^[a-z0-9/._-]+$");
    private static final Pattern LEGACY_SOUND_ENUM_PATTERN = Pattern.compile("^[a-z0-9_]+$");

    public record SoundSpec(
            boolean valid,
            String namespace,
            String path,
            String canonicalId,
            boolean customNamespace,
            String error
    ) {
        public NamespacedKey toNamespacedKey() {
            return valid ? new NamespacedKey(namespace, path) : null;
        }
    }

    private MxCommonMechanics() {}

    public static double computeClampedHeal(double currentHealth, double maxHealth, double amount, boolean overheal) {
        if (!Double.isFinite(amount) || amount <= 0.0) return currentHealth;
        double next = currentHealth + amount;
        return overheal ? Math.max(0.0, next) : Math.min(Math.max(0.0, maxHealth), next);
    }

    public static Vector computeVelocityVector(Vector current, double x, double y, double z, String mode, double maxSpeed) {
        double cap = Math.max(0.1, maxSpeed);
        Vector cur = current != null ? current.clone() : new Vector(0, 0, 0);
        String m = mode == null ? "SET" : mode.trim().toUpperCase(Locale.ROOT);
        Vector out = switch (m) {
            case "ADD" -> cur.add(new Vector(x, y, z));
            case "MULTIPLY", "MULT", "SCALE" -> new Vector(cur.getX() * x, cur.getY() * y, cur.getZ() * z);
            default -> new Vector(x, y, z);
        };
        if (!Double.isFinite(out.getX()) || !Double.isFinite(out.getY()) || !Double.isFinite(out.getZ())) {
            return new Vector(0, 0, 0);
        }
        if (out.length() > cap) {
            out.normalize().multiply(cap);
        }
        return out;
    }

    private static String unwrapSingleQuotes(String trimmed) {
        if (trimmed.length() >= 2) {
            char first = trimmed.charAt(0);
            char last = trimmed.charAt(trimmed.length() - 1);
            if ((first == '"' && last == '"') || (first == '\'' && last == '\'')) {
                return trimmed.substring(1, trimmed.length() - 1).trim();
            }
        }
        return trimmed;
    }

    public static SoundSpec parseSoundSpec(String raw) {
        if (raw == null || raw.isBlank()) {
            return new SoundSpec(true, "minecraft", DEFAULT_SOUND_PATH, "minecraft:" + DEFAULT_SOUND_PATH, false, null);
        }
        String trimmed = unwrapSingleQuotes(raw.trim());
        if (trimmed.isEmpty()) {
            return new SoundSpec(true, "minecraft", DEFAULT_SOUND_PATH, "minecraft:" + DEFAULT_SOUND_PATH, false, null);
        }
        String lower = trimmed.toLowerCase(Locale.ROOT);
        int firstColon = lower.indexOf(':');
        if (firstColon >= 0) {
            if (lower.indexOf(':', firstColon + 1) >= 0) {
                return new SoundSpec(false, null, null, null, false,
                        "Invalid sound ID (multiple colons): " + raw.trim());
            }
            String ns = lower.substring(0, firstColon);
            String path = lower.substring(firstColon + 1);
            if (!SOUND_NAMESPACE_PATTERN.matcher(ns).matches()) {
                return new SoundSpec(false, null, null, null, false,
                        "Invalid sound namespace '" + ns + "' in: " + raw.trim());
            }
            if (!SOUND_PATH_PATTERN.matcher(path).matches()) {
                return new SoundSpec(false, null, null, null, false,
                        "Invalid sound path '" + path + "' in: " + raw.trim());
            }
            boolean custom = !"minecraft".equals(ns);
            return new SoundSpec(true, ns, path, ns + ":" + path, custom, null);
        }
        String path;
        if (lower.indexOf('.') >= 0 || lower.indexOf('/') >= 0) {
            path = lower;
        } else {
            if (!LEGACY_SOUND_ENUM_PATTERN.matcher(lower).matches()) {
                return new SoundSpec(false, null, null, null, false,
                        "Invalid sound ID: " + raw.trim());
            }
            path = lower.replace('_', '.');
        }
        if (!SOUND_PATH_PATTERN.matcher(path).matches()) {
            return new SoundSpec(false, null, null, null, false,
                    "Invalid sound path '" + path + "' in: " + raw.trim());
        }
        return new SoundSpec(true, "minecraft", path, "minecraft:" + path, false, null);
    }

    public static String parseSoundName(String raw) {
        if (raw == null || raw.isBlank()) {
            return DEFAULT_SOUND_PATH;
        }
        String trimmed = unwrapSingleQuotes(raw.trim());
        boolean explicitNamespace = trimmed.indexOf(':') >= 0;
        SoundSpec spec = parseSoundSpec(raw);
        if (!spec.valid()) {
            return raw.trim();
        }
        if (spec.customNamespace() || explicitNamespace) {
            return spec.canonicalId();
        }
        return spec.path();
    }

    private static Location resolveTargetLocation(SkillMetadata data, AbstractEntity target, AbstractLocation absLoc, boolean fromOrigin) {
        if (absLoc != null) {
            Location l = BukkitAdapter.adapt(absLoc);
            if (l != null) return l;
        }
        if (fromOrigin && data != null && data.getOrigin() != null) {
            Location l = BukkitAdapter.adapt(data.getOrigin());
            if (l != null) return l;
        }
        if (target != null && target.getLocation() != null) {
            return BukkitAdapter.adapt(target.getLocation());
        }
        return MythicMobsContextBuilder.resolveExecutionStartLocation(data, fromOrigin);
    }

    public static final class MxHealMechanic implements SyncMechanic, ITargetedEntitySkill, INoTargetSkill {
        private final VariableResolver resolver;
        private final String amountExpr;
        private final boolean overheal;

        public MxHealMechanic(VariableResolver resolver, MythicLineConfig mlc) {
            this.resolver = resolver;
            this.amountExpr = mlc.getString(new String[]{"amount", "a", "heal"}, "4");
            this.overheal = mlc.getBoolean(new String[]{"overheal", "oh"}, false);
        }

        @Override
        public SkillResult cast(SkillMetadata data) {
            return heal(data, data != null && data.getCaster() != null ? data.getCaster().getEntity() : null);
        }

        @Override
        public SkillResult castAtEntity(SkillMetadata data, AbstractEntity target) {
            return heal(data, target);
        }

        private SkillResult heal(SkillMetadata data, AbstractEntity target) {
            if (target == null || !(target.getBukkitEntity() instanceof LivingEntity le) || !le.isValid() || le.isDead()) {
                return SkillResult.INVALID_TARGET;
            }
            VariableContext ctx = MythicMobsContextBuilder.fromSkillMetadata(data, target);
            double amt = resolver != null ? resolver.resolveDouble(amountExpr, ctx, 0.0) : 0.0;
            AttributeInstance maxAttr = le.getAttribute(Attribute.MAX_HEALTH);
            double maxHp = maxAttr != null ? maxAttr.getValue() : 20.0;
            le.setHealth(computeClampedHeal(le.getHealth(), maxHp, amt, overheal));
            return SkillResult.SUCCESS;
        }
    }

    public static final class MxPotionMechanic implements ITargetedEntitySkill, INoTargetSkill {
        private final boolean excludeCaster;
        private final Plugin plugin;
        private final dev.mythicexpansion.core.scheduler.SchedulerAdapter schedulerAdapter;
        private final VariableResolver resolver;
        private final Function<String, PotionEffectType> effectLookup;
        private final String typeRaw;
        private final String durationExpr;
        private final String levelExpr;
        private final boolean ambient;
        private final boolean particles;
        private final boolean icon;

        public MxPotionMechanic(VariableResolver resolver, MythicLineConfig mlc) {
            this(null, new dev.mythicexpansion.core.scheduler.SchedulerAdapter(), resolver, mlc,
                    MxPotionMechanic::resolvePotionEffectType);
        }

        public MxPotionMechanic(
                Plugin plugin,
                dev.mythicexpansion.core.scheduler.SchedulerAdapter schedulerAdapter,
                VariableResolver resolver,
                MythicLineConfig mlc
        ) {
            this(plugin, schedulerAdapter, resolver, mlc, MxPotionMechanic::resolvePotionEffectType);
        }

        public MxPotionMechanic(
                Plugin plugin,
                dev.mythicexpansion.core.scheduler.SchedulerAdapter schedulerAdapter,
                VariableResolver resolver,
                MythicLineConfig mlc,
                Function<String, PotionEffectType> effectLookup
        ) {
            this.plugin = plugin;
            this.schedulerAdapter = schedulerAdapter != null
                    ? schedulerAdapter
                    : new dev.mythicexpansion.core.scheduler.SchedulerAdapter();
            this.excludeCaster = mlc.getBoolean(new String[]{"excludeCaster"}, false);
            this.resolver = resolver;
            this.effectLookup = effectLookup != null ? effectLookup : MxPotionMechanic::resolvePotionEffectType;
            this.typeRaw = mlc.getString(new String[]{"type", "t", "effect"}, "SPEED");
            this.durationExpr = mlc.getString(new String[]{"duration", "d", "ticks"}, "100");
            this.levelExpr = mlc.getString(new String[]{"level", "l", "amplifier", "amp"}, "0");
            this.ambient = mlc.getBoolean(new String[]{"ambient"}, false);
            this.particles = mlc.getBoolean(new String[]{"particles", "hasParticles"}, true);
            this.icon = mlc.getBoolean(new String[]{"icon", "hasIcon"}, true);
        }

        @Override
        public ThreadSafetyLevel getThreadSafetyLevel() {
            return ThreadSafetyLevel.SYNC_ONLY;
        }

        public static String normalizePotionKey(String rawName) {
            if (rawName == null || rawName.isBlank()) {
                return "";
            }
            String lower = unwrapSingleQuotes(rawName.trim()).toLowerCase(Locale.ROOT);
            if (lower.startsWith("minecraft:")) {
                lower = lower.substring("minecraft:".length());
            }
            return switch (lower) {
                case "slow" -> "slowness";
                case "increase_damage" -> "strength";
                case "damage_resistance" -> "resistance";
                case "fast_digging" -> "haste";
                case "slow_digging" -> "mining_fatigue";
                case "jump" -> "jump_boost";
                case "confusion" -> "nausea";
                case "heal" -> "instant_health";
                case "harm" -> "instant_damage";
                default -> lower;
            };
        }

        public static PotionEffectType resolvePotionEffectType(String rawName) {
            if (Bukkit.getServer() == null) {
                return null;
            }
            String keyName = normalizePotionKey(rawName);
            if (keyName.isEmpty()) {
                return null;
            }
            NamespacedKey key = NamespacedKey.fromString(keyName);
            if (key == null) {
                return null;
            }
            try {
                return Registry.POTION_EFFECT_TYPE.get(key);
            } catch (Throwable ignored) {
                return null;
            }
        }

        @Override
        public SkillResult cast(SkillMetadata data) {
            return apply(data, data != null && data.getCaster() != null ? data.getCaster().getEntity() : null);
        }

        @Override
        public SkillResult castAtEntity(SkillMetadata data, AbstractEntity target) {
            return apply(data, target);
        }

        private SkillResult apply(SkillMetadata data, AbstractEntity target) {
            if (excludeCaster && (target == null || data == null || data.getCaster() == null
                    || data.getCaster().getEntity() == null || java.util.Objects.equals(
                    data.getCaster().getEntity().getUniqueId(), target.getUniqueId()))) return SkillResult.INVALID_TARGET;
            if (target == null || !(target.getBukkitEntity() instanceof LivingEntity le)) {
                return SkillResult.INVALID_TARGET;
            }
            VariableContext ctx = MythicMobsContextBuilder.fromSkillMetadata(data, target);
            String resolvedType = resolver != null ? resolver.resolveString(typeRaw, ctx) : typeRaw;
            String normalizedKey = normalizePotionKey(resolvedType);
            PotionEffectType type = effectLookup.apply(normalizedKey);
            if (type == null) {
                return SkillResult.INVALID_CONFIG;
            }
            int duration = Math.max(1, resolver != null ? resolver.resolveInt(durationExpr, ctx, 100) : 100);
            int amp = Math.max(0, resolver != null ? resolver.resolveInt(levelExpr, ctx, 0) : 0);
            PotionEffect effect = new PotionEffect(type, duration, amp, ambient, particles, icon);

            if (schedulerAdapter.isOnEntityThread(le)) {
                if (!le.isValid() || le.isDead()) {
                    return SkillResult.INVALID_TARGET;
                }
                le.addPotionEffect(effect);
                return SkillResult.SUCCESS;
            }

            Plugin effectivePlugin = resolveEffectivePlugin();
            if (effectivePlugin == null || !effectivePlugin.isEnabled()) {
                return SkillResult.CONDITION_FAILED;
            }
            UUID expectedUuid = le.getUniqueId();
            UUID expectedWorldUid = le.getWorld() != null ? le.getWorld().getUID() : null;
            AtomicBoolean applied = new AtomicBoolean(false);
            schedulerAdapter.runAtEntity(effectivePlugin, le, () -> {
                if (!effectivePlugin.isEnabled()) {
                    return;
                }
                if (!le.isValid() || le.isDead()) {
                    return;
                }
                if (!expectedUuid.equals(le.getUniqueId())) {
                    return;
                }
                if (expectedWorldUid != null && (le.getWorld() == null || !expectedWorldUid.equals(le.getWorld().getUID()))) {
                    return;
                }
                if (applied.compareAndSet(false, true)) {
                    le.addPotionEffect(effect);
                }
            });
            return SkillResult.SUCCESS;
        }

        private Plugin resolveEffectivePlugin() {
            if (plugin != null) {
                return plugin;
            }
            if (Bukkit.getServer() == null) {
                return null;
            }
            try {
                return Bukkit.getPluginManager().getPlugin("MythicExpansion");
            } catch (Throwable ignored) {
                return null;
            }
        }
    }

    public static final class MxParticleMechanic implements SyncMechanic, ITargetedEntitySkill, ITargetedLocationSkill, INoTargetSkill {
        private final VariableResolver resolver;
        private final String particleRaw;
        private final String amountExpr;
        private final String hSpreadExpr;
        private final String vSpreadExpr;
        private final String speedExpr;
        private final String yOffsetExpr;
        private final boolean fromOrigin;

        public MxParticleMechanic(VariableResolver resolver, MythicLineConfig mlc) {
            this.resolver = resolver;
            this.particleRaw = mlc.getString(new String[]{"particle", "p", "type"}, "FLAME");
            this.amountExpr = mlc.getString(new String[]{"amount", "a", "count"}, "10");
            this.hSpreadExpr = mlc.getString(new String[]{"hSpread", "hs", "h"}, "0.3");
            this.vSpreadExpr = mlc.getString(new String[]{"vSpread", "vs", "v"}, "0.3");
            this.speedExpr = mlc.getString(new String[]{"speed", "s"}, "0.02");
            this.yOffsetExpr = mlc.getString(new String[]{"yOffset", "y"}, "0.5");
            this.fromOrigin = mlc.getBoolean(new String[]{"fromOrigin", "fo"}, false);
        }

        @Override
        public SkillResult cast(SkillMetadata data) {
            return spawn(data, null, null);
        }

        @Override
        public SkillResult castAtEntity(SkillMetadata data, AbstractEntity target) {
            return spawn(data, target, null);
        }

        @Override
        public SkillResult castAtLocation(SkillMetadata data, AbstractLocation loc) {
            return spawn(data, null, loc);
        }

        private SkillResult spawn(SkillMetadata data, AbstractEntity target, AbstractLocation absLoc) {
            Location loc = resolveTargetLocation(data, target, absLoc, fromOrigin);
            if (loc == null || loc.getWorld() == null) return SkillResult.INVALID_TARGET;
            VariableContext ctx = MythicMobsContextBuilder.fromSkillMetadata(data, target);
            String pName = (resolver != null ? resolver.resolveString(particleRaw, ctx) : particleRaw).trim().toUpperCase(Locale.ROOT);
            Particle particle;
            try {
                particle = Particle.valueOf(pName);
            } catch (IllegalArgumentException ex) {
                particle = Particle.FLAME;
            }
            int amt = Math.max(1, Math.min(200, resolver != null ? resolver.resolveInt(amountExpr, ctx, 10) : 10));
            double hs = Math.max(0.0, resolver != null ? resolver.resolveDouble(hSpreadExpr, ctx, 0.3) : 0.3);
            double vs = Math.max(0.0, resolver != null ? resolver.resolveDouble(vSpreadExpr, ctx, 0.3) : 0.3);
            double sp = Math.max(0.0, resolver != null ? resolver.resolveDouble(speedExpr, ctx, 0.02) : 0.02);
            double yOff = resolver != null ? resolver.resolveDouble(yOffsetExpr, ctx, 0.5) : 0.5;
            dev.mythicexpansion.core.compat.SafeParticleSpawner.spawn(loc.getWorld(), particle, loc.clone().add(0, yOff, 0), amt, hs, vs, hs, sp);
            return SkillResult.SUCCESS;
        }
    }

    public static final class MxSoundMechanic implements SyncMechanic, ITargetedEntitySkill, ITargetedLocationSkill, INoTargetSkill {
        private final VariableResolver resolver;
        private final String soundExpr;
        private final String volumeExpr;
        private final String pitchExpr;
        private final boolean fromOrigin;
        private final Logger logger;
        private final Function<NamespacedKey, Sound> vanillaSoundLookup;

        public MxSoundMechanic(VariableResolver resolver, MythicLineConfig mlc) {
            this(resolver, mlc, null, MxSoundMechanic::lookupVanillaSound);
        }

        public MxSoundMechanic(VariableResolver resolver, MythicLineConfig mlc, Logger logger) {
            this(resolver, mlc, logger, MxSoundMechanic::lookupVanillaSound);
        }

        public MxSoundMechanic(
                VariableResolver resolver,
                MythicLineConfig mlc,
                Logger logger,
                Function<NamespacedKey, Sound> vanillaSoundLookup
        ) {
            this.resolver = resolver;
            this.soundExpr = mlc.getString(new String[]{"sound", "s"}, DEFAULT_SOUND_PATH);
            this.volumeExpr = mlc.getString(new String[]{"volume", "v"}, "1.0");
            this.pitchExpr = mlc.getString(new String[]{"pitch", "p"}, "1.0");
            this.fromOrigin = mlc.getBoolean(new String[]{"fromOrigin", "fo"}, false);
            this.logger = logger;
            this.vanillaSoundLookup = vanillaSoundLookup != null ? vanillaSoundLookup : MxSoundMechanic::lookupVanillaSound;
        }

        private static Sound lookupVanillaSound(NamespacedKey key) {
            if (key == null || Bukkit.getServer() == null) {
                return null;
            }
            try {
                return Registry.SOUNDS.get(key);
            } catch (Throwable ignored) {
                return null;
            }
        }

        private static String describeSkillContext(SkillMetadata data) {
            if (data == null) {
                return "<unknown>";
            }
            try {
                if (data.getCause() != null) {
                    return String.valueOf(data.getCause());
                }
            } catch (Throwable ignored) {
            }
            return "<unknown>";
        }

        @Override
        public SkillResult cast(SkillMetadata data) {
            return play(data, null, null);
        }

        @Override
        public SkillResult castAtEntity(SkillMetadata data, AbstractEntity target) {
            return play(data, target, null);
        }

        @Override
        public SkillResult castAtLocation(SkillMetadata data, AbstractLocation loc) {
            return play(data, null, loc);
        }

        private SkillResult play(SkillMetadata data, AbstractEntity target, AbstractLocation absLoc) {
            Location loc = resolveTargetLocation(data, target, absLoc, fromOrigin);
            if (loc == null || loc.getWorld() == null) return SkillResult.INVALID_TARGET;
            VariableContext ctx = MythicMobsContextBuilder.fromSkillMetadata(data, target);
            String resolvedSound = resolver != null ? resolver.resolveString(soundExpr, ctx) : soundExpr;
            SoundSpec spec = parseSoundSpec(resolvedSound);
            if (!spec.valid()) {
                if (logger != null) {
                    logger.warning("[mxSound] Invalid sound in skill '" + describeSkillContext(data)
                            + "' value='" + resolvedSound + "': " + spec.error());
                }
                return SkillResult.INVALID_CONFIG;
            }
            float vol = (float) Math.max(0.0, Math.min(8.0, resolver != null ? resolver.resolveDouble(volumeExpr, ctx, 1.0) : 1.0));
            float pitch = (float) Math.max(0.5, Math.min(2.0, resolver != null ? resolver.resolveDouble(pitchExpr, ctx, 1.0) : 1.0));
            try {
                if (!spec.customNamespace()) {
                    Sound sound = vanillaSoundLookup.apply(spec.toNamespacedKey());
                    if (sound != null) {
                        loc.getWorld().playSound(loc, sound, vol, pitch);
                        return SkillResult.SUCCESS;
                    }
                }
                loc.getWorld().playSound(loc, spec.canonicalId(), vol, pitch);
                return SkillResult.SUCCESS;
            } catch (IllegalArgumentException ex) {
                if (logger != null) {
                    logger.warning("[mxSound] Failed playing sound in skill '" + describeSkillContext(data)
                            + "' value='" + spec.canonicalId() + "': " + ex.getMessage());
                }
                return SkillResult.INVALID_CONFIG;
            }
        }
    }

    public static final class MxTeleportMechanic implements SyncMechanic, ITargetedEntitySkill, ITargetedLocationSkill, INoTargetSkill {
        private final VariableResolver resolver;
        private final String xExpr;
        private final String yExpr;
        private final String zExpr;
        private final boolean relative;
        private final boolean fromOrigin;

        public MxTeleportMechanic(VariableResolver resolver, MythicLineConfig mlc) {
            this.resolver = resolver;
            this.xExpr = mlc.getString(new String[]{"x"}, "0");
            this.yExpr = mlc.getString(new String[]{"y"}, "0");
            this.zExpr = mlc.getString(new String[]{"z"}, "0");
            this.relative = mlc.getBoolean(new String[]{"relative", "rel"}, true);
            this.fromOrigin = mlc.getBoolean(new String[]{"fromOrigin", "fo"}, false);
        }

        @Override
        public SkillResult cast(SkillMetadata data) {
            return tp(data, data != null && data.getCaster() != null ? data.getCaster().getEntity() : null, null);
        }

        @Override
        public SkillResult castAtEntity(SkillMetadata data, AbstractEntity target) {
            return tp(data, target, null);
        }

        @Override
        public SkillResult castAtLocation(SkillMetadata data, AbstractLocation loc) {
            AbstractEntity caster = data != null && data.getCaster() != null ? data.getCaster().getEntity() : null;
            return tp(data, caster, loc);
        }

        private SkillResult tp(SkillMetadata data, AbstractEntity target, AbstractLocation absLoc) {
            if (target == null || target.getBukkitEntity() == null) return SkillResult.INVALID_TARGET;
            Entity ent = target.getBukkitEntity();
            VariableContext ctx = MythicMobsContextBuilder.fromSkillMetadata(data, target);
            if (absLoc != null) {
                Location l = BukkitAdapter.adapt(absLoc);
                if (l != null) {
                    ent.teleport(l);
                    return SkillResult.SUCCESS;
                }
            }
            Location base = fromOrigin && data != null && data.getOrigin() != null
                    ? BukkitAdapter.adapt(data.getOrigin())
                    : ent.getLocation();
            if (base == null || base.getWorld() == null) return SkillResult.INVALID_TARGET;
            double dx = resolver != null ? resolver.resolveDouble(xExpr, ctx, 0.0) : 0.0;
            double dy = resolver != null ? resolver.resolveDouble(yExpr, ctx, 0.0) : 0.0;
            double dz = resolver != null ? resolver.resolveDouble(zExpr, ctx, 0.0) : 0.0;
            Location dest = relative
                    ? base.clone().add(dx, dy, dz)
                    : new Location(base.getWorld(), dx, dy, dz, base.getYaw(), base.getPitch());
            ent.teleport(dest);
            return SkillResult.SUCCESS;
        }
    }

    public static final class MxVelocityMechanic implements SyncMechanic, ITargetedEntitySkill, INoTargetSkill {
        private final boolean excludeCaster;
        private final VariableResolver resolver;
        private final String xExpr;
        private final String yExpr;
        private final String zExpr;
        private final String mode;
        private final double maxSpeed;

        public MxVelocityMechanic(VariableResolver resolver, MythicLineConfig mlc) {
            this.excludeCaster = mlc.getBoolean(new String[]{"excludeCaster"}, false);
            this.resolver = resolver;
            this.xExpr = mlc.getString(new String[]{"x"}, "0");
            this.yExpr = mlc.getString(new String[]{"y"}, "0.4");
            this.zExpr = mlc.getString(new String[]{"z"}, "0");
            this.mode = mlc.getString(new String[]{"mode", "m"}, "SET");
            this.maxSpeed = Math.max(0.5, mlc.getDouble(new String[]{"maxSpeed", "cap"}, 4.0));
        }

        @Override
        public SkillResult cast(SkillMetadata data) {
            return apply(data, data != null && data.getCaster() != null ? data.getCaster().getEntity() : null);
        }

        @Override
        public SkillResult castAtEntity(SkillMetadata data, AbstractEntity target) {
            return apply(data, target);
        }

        private SkillResult apply(SkillMetadata data, AbstractEntity target) {
            if (excludeCaster && (target == null || data == null || data.getCaster() == null
                    || data.getCaster().getEntity() == null || java.util.Objects.equals(
                    data.getCaster().getEntity().getUniqueId(), target.getUniqueId()))) return SkillResult.INVALID_TARGET;
            if (target == null || target.getBukkitEntity() == null) return SkillResult.INVALID_TARGET;
            Entity ent = target.getBukkitEntity();
            VariableContext ctx = MythicMobsContextBuilder.fromSkillMetadata(data, target);
            double vx = resolver != null ? resolver.resolveDouble(xExpr, ctx, 0.0) : 0.0;
            double vy = resolver != null ? resolver.resolveDouble(yExpr, ctx, 0.0) : 0.0;
            double vz = resolver != null ? resolver.resolveDouble(zExpr, ctx, 0.0) : 0.0;
            if ("AWAY".equalsIgnoreCase(mode)) {
                if (data == null || data.getCaster() == null || data.getCaster().getEntity() == null) return SkillResult.INVALID_TARGET;
                var caster = data.getCaster().getEntity().getBukkitEntity();
                if (caster == null || caster.getWorld() != ent.getWorld()) return SkillResult.INVALID_TARGET;
                var direction = ent.getLocation().subtract(caster.getLocation()).toVector().setY(0);
                if (direction.lengthSquared() < 1e-8) return SkillResult.CONDITION_FAILED;
                direction.normalize().multiply(vx);
                ent.setVelocity(computeVelocityVector(ent.getVelocity(), direction.getX(), vy, direction.getZ(), "SET", maxSpeed));
            } else {
                ent.setVelocity(computeVelocityVector(ent.getVelocity(), vx, vy, vz, mode, maxSpeed));
            }
            return SkillResult.SUCCESS;
        }
    }
}
