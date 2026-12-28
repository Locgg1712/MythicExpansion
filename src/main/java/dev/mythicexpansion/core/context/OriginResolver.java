package dev.mythicexpansion.core.context;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.util.Vector;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Resolves custom execution origins from caster, target, explicit coordinates,
 * targeter expressions ({@code origin=@targeter}), Cartesian offsets, and
 * directional (forward/side/up) offsets.
 */
public final class OriginResolver {

    @FunctionalInterface
    public interface TargeterOriginProvider {
        List<Location> resolveTargeter(String targeterExpression);
    }

    @FunctionalInterface
    public interface PinOriginProvider {
        java.util.Optional<Location> resolvePin(String pinId);
    }

    private OriginResolver() {}

    /**
     * Resolves an anchor/pin origin with explicit missing-anchor policy ({@code CANCEL},
     * {@code FALLBACK_LAST_KNOWN}, or {@code FALLBACK_CASTER}) while keeping the resolved origin
     * decoupled from subsequent caster movement.
     */
    public static java.util.Optional<Location> resolveWithAnchor(
            OriginSpec spec,
            String pinId,
            OriginSpec.AnchorMissingPolicy missingPolicy,
            Location lastKnownLocation,
            Location casterLocation,
            PinOriginProvider pinProvider
    ) {
        OriginSpec.AnchorMissingPolicy policy = missingPolicy != null
                ? missingPolicy
                : OriginSpec.AnchorMissingPolicy.CANCEL;
        Location base = null;
        if (pinProvider != null && pinId != null && !pinId.isBlank()) {
            base = pinProvider.resolvePin(pinId.trim()).orElse(null);
        }
        if (base == null || !isFiniteLocation(base)) {
            base = switch (policy) {
                case CANCEL -> null;
                case FALLBACK_LAST_KNOWN -> lastKnownLocation;
                case FALLBACK_CASTER -> casterLocation;
            };
        }
        if (base == null || !isFiniteLocation(base)) {
            return java.util.Optional.empty();
        }
        Location copy = base.clone();
        return java.util.Optional.of(spec != null ? applyOffsets(copy, spec) : copy);
    }

    public static PinOriginProvider fromPinEngine(dev.mythicexpansion.modules.pin.PinEngine pinEngine) {
        return fromPinEngine(pinEngine, null);
    }

    public static PinOriginProvider fromPinEngine(
            dev.mythicexpansion.modules.pin.PinEngine pinEngine,
            World referenceWorld
    ) {
        return fromPinEngine(pinEngine, referenceWorld, null);
    }

    public static PinOriginProvider fromPinEngine(
            dev.mythicexpansion.modules.pin.PinEngine pinEngine,
            World referenceWorld,
            java.util.UUID ownerId
    ) {
        if (pinEngine == null) {
            return null;
        }
        return pinId -> {
            if (pinId == null || pinId.isBlank()) {
                return java.util.Optional.empty();
            }
            return pinEngine.getLocationForOwner(ownerId, pinId.trim()).flatMap(pin -> {
                if (Bukkit.getServer() != null) {
                    World w = Bukkit.getWorld(pin.worldName());
                    if (w == null) {
                        return java.util.Optional.empty();
                    }
                    return java.util.Optional.of(new Location(w, pin.x(), pin.y(), pin.z()));
                }
                World headlessWorld = (referenceWorld != null
                        && pin.worldName() != null
                        && pin.worldName().equals(referenceWorld.getName()))
                        ? referenceWorld
                        : null;
                return java.util.Optional.of(new Location(headlessWorld, pin.x(), pin.y(), pin.z()));
            });
        };
    }

    public static Location resolve(
            OriginSpec spec,
            Location currentOrigin,
            Entity casterEntity,
            Entity targetEntity
    ) {
        return resolve(spec, currentOrigin, casterEntity, targetEntity, null, null);
    }

    public static Location resolve(
            OriginSpec spec,
            Location currentOrigin,
            Entity casterEntity,
            Entity targetEntity,
            TargeterOriginProvider targeterProvider
    ) {
        return resolve(spec, currentOrigin, casterEntity, targetEntity, targeterProvider, null);
    }

    public static Location resolve(
            OriginSpec spec,
            Location currentOrigin,
            Entity casterEntity,
            Entity targetEntity,
            TargeterOriginProvider targeterProvider,
            PinOriginProvider pinProvider
    ) {
        List<Location> all = resolveAll(spec, currentOrigin, casterEntity, targetEntity, targeterProvider, pinProvider);
        return all.isEmpty() ? null : all.get(0);
    }

    /**
     * Resolves one or multiple execution origins honoring {@code origin=@targeter},
     * selection modes ({@code FIRST}, {@code NEAREST}, {@code FARTHEST}, {@code RANDOM}, {@code ALL}),
     * empty-result fallback/cancel policies, world-mismatch checks, and local/world offsets.
     */
    public static List<Location> resolveAll(
            OriginSpec spec,
            Location currentOrigin,
            Entity casterEntity,
            Entity targetEntity,
            TargeterOriginProvider targeterProvider
    ) {
        return resolveAll(spec, currentOrigin, casterEntity, targetEntity, targeterProvider, null);
    }

    public static List<Location> resolveAll(
            OriginSpec spec,
            Location currentOrigin,
            Entity casterEntity,
            Entity targetEntity,
            TargeterOriginProvider targeterProvider,
            PinOriginProvider pinProvider
    ) {
        if (spec == null) {
            return currentOrigin != null ? List.of(currentOrigin.clone()) : List.of();
        }
        Location reference = casterEntity != null ? casterEntity.getLocation() : currentOrigin;
        World refWorld = reference != null ? reference.getWorld() : (currentOrigin != null ? currentOrigin.getWorld() : null);

        if (spec.type() == OriginSpec.OriginType.PIN) {
            Location pinLoc = null;
            String pinId = spec.targeterExpression();
            if (pinProvider != null && pinId != null && !pinId.isBlank()) {
                pinLoc = pinProvider.resolvePin(pinId.trim()).orElse(null);
            }
            if (pinLoc == null || !isFiniteLocation(pinLoc)) {
                return resolveEmptyFallback(spec, currentOrigin, casterEntity);
            }
            if (spec.requireSameWorld() && refWorld != null && !refWorld.equals(pinLoc.getWorld())) {
                return resolveEmptyFallback(spec, currentOrigin, casterEntity);
            }
            return List.of(applyOffsets(pinLoc.clone(), spec));
        }

        if (spec.type() == OriginSpec.OriginType.TARGETER) {
            List<Location> raw = (targeterProvider != null && spec.targeterExpression() != null && !spec.targeterExpression().isBlank())
                    ? targeterProvider.resolveTargeter(spec.targeterExpression())
                    : List.of();

            List<Location> valid = new ArrayList<>();
            if (raw != null) {
                for (Location loc : raw) {
                    if (loc == null || !isFiniteLocation(loc)) continue;
                    if (spec.requireSameWorld() && refWorld != null && loc.getWorld() != null && !refWorld.equals(loc.getWorld())) {
                        continue;
                    }
                    valid.add(loc.clone());
                }
            }

            if (valid.isEmpty()) {
                return resolveEmptyFallback(spec, currentOrigin, casterEntity);
            }

            List<Location> selected = selectLocations(valid, spec.selectionMode(), reference);
            List<Location> transformed = new ArrayList<>(selected.size());
            for (Location loc : selected) {
                transformed.add(applyOffsets(loc.clone(), spec));
            }
            return List.copyOf(transformed);
        }

        Location base = resolveBase(spec, currentOrigin, casterEntity, targetEntity);
        if (base == null || !isFiniteLocation(base)) {
            return List.of();
        }
        if (spec.requireSameWorld() && refWorld != null && base.getWorld() != null && !refWorld.equals(base.getWorld())) {
            return resolveEmptyFallback(spec, currentOrigin, casterEntity);
        }
        return List.of(applyOffsets(base.clone(), spec));
    }

    private static List<Location> resolveEmptyFallback(OriginSpec spec, Location currentOrigin, Entity casterEntity) {
        Location fallback = switch (spec.emptyPolicy()) {
            case CANCEL -> null;
            case FALLBACK_CASTER -> casterEntity != null ? casterEntity.getLocation() : currentOrigin;
            case FALLBACK_CURRENT -> currentOrigin != null ? currentOrigin : (casterEntity != null ? casterEntity.getLocation() : null);
        };
        if (fallback == null || !isFiniteLocation(fallback)) {
            return List.of();
        }
        return List.of(applyOffsets(fallback.clone(), spec));
    }

    private static List<Location> selectLocations(List<Location> candidates, OriginSpec.SelectionMode mode, Location reference) {
        if (candidates.size() <= 1 || mode == OriginSpec.SelectionMode.ALL) {
            return candidates;
        }
        return switch (mode) {
            case FIRST -> List.of(candidates.get(0));
            case RANDOM -> List.of(candidates.get(ThreadLocalRandom.current().nextInt(candidates.size())));
            case NEAREST -> {
                if (reference == null) yield List.of(candidates.get(0));
                Location best = candidates.stream()
                        .min(Comparator.comparingDouble(loc -> safeDistanceSquared(loc, reference)))
                        .orElse(candidates.get(0));
                yield List.of(best);
            }
            case FARTHEST -> {
                if (reference == null) yield List.of(candidates.get(candidates.size() - 1));
                Location best = candidates.stream()
                        .max(Comparator.comparingDouble(loc -> safeDistanceSquared(loc, reference)))
                        .orElse(candidates.get(0));
                yield List.of(best);
            }
            case ALL -> candidates;
        };
    }

    private static double safeDistanceSquared(Location a, Location b) {
        if (a.getWorld() != null && b.getWorld() != null && !a.getWorld().equals(b.getWorld())) {
            return Double.MAX_VALUE;
        }
        return a.toVector().distanceSquared(b.toVector());
    }

    private static boolean isFiniteLocation(Location loc) {
        return Double.isFinite(loc.getX()) && Double.isFinite(loc.getY()) && Double.isFinite(loc.getZ());
    }

    private static Location resolveBase(
            OriginSpec spec,
            Location currentOrigin,
            Entity casterEntity,
            Entity targetEntity
    ) {
        return switch (spec.type()) {
            case CASTER -> casterEntity != null ? casterEntity.getLocation() : currentOrigin;
            case CASTER_EYE -> {
                if (casterEntity instanceof LivingEntity living) {
                    yield living.getEyeLocation();
                }
                yield casterEntity != null ? casterEntity.getLocation() : currentOrigin;
            }
            case TARGET -> targetEntity != null ? targetEntity.getLocation() : currentOrigin;
            case TARGET_EYE -> {
                if (targetEntity instanceof LivingEntity living) {
                    yield living.getEyeLocation();
                }
                yield targetEntity != null ? targetEntity.getLocation() : currentOrigin;
            }
            case EXPLICIT -> {
                World world = null;
                if (spec.worldName() != null && !spec.worldName().isBlank()) {
                    world = Bukkit.getServer() != null ? Bukkit.getWorld(spec.worldName()) : null;
                }
                if (world == null && currentOrigin != null) {
                    world = currentOrigin.getWorld();
                }
                if (world == null && casterEntity != null) {
                    world = casterEntity.getWorld();
                }
                if (world == null && Bukkit.getServer() != null) {
                    yield null;
                }
                float yaw = spec.yaw() != null ? spec.yaw() : (currentOrigin != null ? currentOrigin.getYaw() : 0f);
                float pitch = spec.pitch() != null ? spec.pitch() : (currentOrigin != null ? currentOrigin.getPitch() : 0f);
                yield new Location(world, spec.x(), spec.y(), spec.z(), yaw, pitch);
            }
            case PIN -> null;
            case CURRENT, TARGETER -> currentOrigin != null ? currentOrigin : (casterEntity != null ? casterEntity.getLocation() : null);
        };
    }

    /**
     * Applies world offsets and directional basis offsets (forward, right/side, up).
     * Pure geometric helper testable without a running server.
     */
    public static Location applyOffsets(Location base, OriginSpec spec) {
        if (spec.yaw() != null) {
            base.setYaw(spec.yaw());
        }
        if (spec.pitch() != null) {
            base.setPitch(spec.pitch());
        }

        if (spec.type() != OriginSpec.OriginType.EXPLICIT) {
            base.add(spec.x(), spec.y(), spec.z());
        }

        if (spec.forward() != 0.0 || spec.side() != 0.0 || spec.up() != 0.0) {
            Vector forwardVec = base.getDirection();
            if (forwardVec.lengthSquared() < 1e-8) {
                forwardVec = new Vector(0, 0, 1);
            } else {
                forwardVec.normalize();
            }

            Vector worldUp = new Vector(0, 1, 0);
            Vector rightVec = forwardVec.clone().crossProduct(worldUp);
            if (rightVec.lengthSquared() < 1e-8) {
                // Looking straight up/down: derive right vector from yaw
                double yawRad = Math.toRadians(base.getYaw());
                rightVec = new Vector(-Math.cos(yawRad), 0, -Math.sin(yawRad));
            } else {
                rightVec.normalize();
            }
            Vector localUp = rightVec.clone().crossProduct(forwardVec).normalize();

            Vector delta = new Vector()
                    .add(forwardVec.multiply(spec.forward()))
                    .add(rightVec.multiply(spec.side()))
                    .add(localUp.multiply(spec.up()));
            base.add(delta);
        }
        return base;
    }
}
