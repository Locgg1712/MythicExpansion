package dev.mythicexpansion.contract;

import dev.mythicexpansion.core.context.OriginResolver;
import dev.mythicexpansion.core.context.OriginSpec;
import dev.mythicexpansion.modules.converter.PackValidatorEngine;
import dev.mythicexpansion.modules.math.ExpressionEngine;
import dev.mythicexpansion.modules.pin.MxPinMechanic;
import dev.mythicexpansion.modules.pin.PinDefinition;
import dev.mythicexpansion.modules.pin.PinEngine;
import dev.mythicexpansion.modules.skill.MetaSkillParameterService;
import dev.mythicexpansion.modules.skill.MxCommonMechanics;
import dev.mythicexpansion.modules.skill.MxMathMechanic;
import dev.mythicexpansion.modules.skill.MxSkillMechanic;
import dev.mythicexpansion.modules.targeter.TargeterConditionEvaluator;
import dev.mythicexpansion.modules.variable.VariableResolver;
import dev.mythicexpansion.modules.variable.VariableStore;
import dev.mythicexpansion.modules.weapon.WeaponCooldownManager;
import dev.mythicexpansion.modules.weapon.WeaponRegistry;
import dev.mythicexpansion.modules.weapon.WeaponSkillEngine;
import io.lumine.mythic.api.adapters.AbstractEntity;
import io.lumine.mythic.api.adapters.AbstractLocation;
import io.lumine.mythic.api.adapters.AbstractWorld;
import io.lumine.mythic.api.config.MythicLineConfig;
import io.lumine.mythic.api.skills.Skill;
import io.lumine.mythic.api.skills.SkillCaster;
import io.lumine.mythic.api.skills.SkillMetadata;
import io.lumine.mythic.api.skills.SkillResult;
import io.lumine.mythic.bukkit.BukkitAdapter;
import io.lumine.mythic.bukkit.MythicBukkit;
import io.lumine.mythic.core.skills.SkillExecutor;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.ArgumentCaptor;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@Tag("contract")
class Milestone332OriginPinContractTest {

    private static VariableResolver variables() {
        return new VariableResolver(ExpressionEngine.defaultEngine(), new VariableStore(), null);
    }

    private static PackValidatorEngine validator() {
        return new PackValidatorEngine(ExpressionEngine.defaultEngine(), new TargeterConditionEvaluator(variables()));
    }

    private static MythicLineConfig mockLineConfig(Map<String, String> values) {
        MythicLineConfig cfg = mock(MythicLineConfig.class);
        when(cfg.getString(any(String[].class), anyString())).thenAnswer(call -> {
            String[] keys = call.getArgument(0);
            for (String k : keys) {
                if (values.containsKey(k)) {
                    return values.get(k);
                }
            }
            return call.getArgument(1);
        });
        when(cfg.getBoolean(any(String[].class), anyBoolean())).thenAnswer(call -> {
            String[] keys = call.getArgument(0);
            for (String k : keys) {
                if (values.containsKey(k)) {
                    return Boolean.parseBoolean(values.get(k));
                }
            }
            return call.getArgument(1);
        });
        when(cfg.getDouble(any(String[].class), anyDouble())).thenAnswer(call -> {
            String[] keys = call.getArgument(0);
            for (String k : keys) {
                if (values.containsKey(k)) {
                    return Double.parseDouble(values.get(k));
                }
            }
            return call.getArgument(1);
        });
        return cfg;
    }

    private static SkillMetadata mockMeta(World world, UUID casterId, Location casterLoc, Location originLoc) {
        Entity casterEntity = mock(Entity.class);
        when(casterEntity.getUniqueId()).thenReturn(casterId);
        when(casterEntity.getWorld()).thenReturn(world);
        when(casterEntity.getLocation()).thenReturn(casterLoc.clone());

        String wName = world.getName();
        AbstractWorld absWorld = mock(AbstractWorld.class);
        when(absWorld.getName()).thenReturn(wName);

        AbstractLocation absOrigin = new AbstractLocation(absWorld, originLoc.getX(), originLoc.getY(), originLoc.getZ(),
                originLoc.getYaw(), originLoc.getPitch());

        AbstractEntity absCaster = mock(AbstractEntity.class);
        when(absCaster.getUniqueId()).thenReturn(casterId);
        when(absCaster.getBukkitEntity()).thenReturn(casterEntity);
        when(absCaster.getLocation()).thenReturn(absOrigin);

        SkillCaster skillCaster = mock(SkillCaster.class);
        when(skillCaster.getEntity()).thenReturn(absCaster);

        SkillMetadata meta = mock(SkillMetadata.class);
        Map<String, Object> storage = new HashMap<>();
        AtomicReference<AbstractLocation> originRef = new AtomicReference<>(absOrigin);
        when(meta.getCaster()).thenReturn(skillCaster);
        when(meta.getOrigin()).thenAnswer(inv -> originRef.get());
        doAnswer(inv -> { originRef.set(inv.getArgument(0)); return null; }).when(meta).setOrigin(any());
        when(meta.getMetadata(any(Class.class), anyString())).thenAnswer(inv -> {
            Class<?> type = inv.getArgument(0);
            Object val = storage.get(inv.getArgument(1));
            return (val != null && type.isInstance(val)) ? Optional.of(val) : Optional.empty();
        });
        doAnswer(inv -> {
            storage.put(inv.getArgument(0), inv.getArgument(1));
            return null;
        }).when(meta).setMetadata(anyString(), any());
        when(meta.deepClone()).thenAnswer(inv -> meta);
        when(meta.getParameters()).thenReturn(new HashMap<>());
        return meta;
    }

    @Test
    void originSpecUnquotesSingleBalancedPairAndRejectsMalformedQuotes() {
        for (String raw : new String[]{"pin:shadow_print", "\"pin:shadow_print\"", "'pin:shadow_print'"}) {
            OriginSpec spec = OriginSpec.parse(raw, null, 0, 0, 0, 0, 0, 0, "FIRST", "CANCEL", false);
            assertEquals(OriginSpec.OriginType.PIN, spec.type(), "Failed for " + raw);
            assertEquals("shadow_print", spec.targeterExpression(), "Failed for " + raw);
            assertEquals(OriginSpec.EmptyPolicy.CANCEL, spec.emptyPolicy());
        }

        assertEquals("pin:shadow_print", OriginSpec.unquoteSinglePair("\"pin:shadow_print\""));
        assertEquals("pin:shadow_print", OriginSpec.unquoteSinglePair("'pin:shadow_print'"));
        assertTrue(OriginSpec.hasMalformedQuotes("\"pin:shadow_print"));
        assertTrue(OriginSpec.hasMalformedQuotes("pin:shadow_print\""));
        assertTrue(OriginSpec.hasMalformedQuotes("'pin:shadow_print"));
        assertTrue(OriginSpec.hasMalformedQuotes("\"\"pin:shadow_print\"\""));
        assertFalse(OriginSpec.hasMalformedQuotes("\"pin:shadow_print\""));

        for (String bad : new String[]{"\"pin:shadow_print", "pin:shadow_print\"", "'pin:shadow_print", "\"\"pin:shadow_print\"\"", "pin:", "pin:\"\""}) {
            assertThrows(IllegalArgumentException.class,
                    () -> OriginSpec.parse(bad, null, 0, 0, 0, 0, 0, 0, "FIRST", "CANCEL", false),
                    "Expected rejection for: " + bad);
        }

        // Runtime mechanics return INVALID_CONFIG rather than throwing.
        World world = mock(World.class);
        when(world.getName()).thenReturn("world");
        SkillMetadata meta = mockMeta(world, UUID.randomUUID(), new Location(world, 0, 64, 0), new Location(world, 0, 64, 0));

        var mxSkillBad = new MxSkillMechanic(
                new MetaSkillParameterService(variables()),
                variables(),
                mockLineConfig(Map.of("skill", "AnySkill", "origin", "\"pin:shadow_print"))
        );
        assertEquals(SkillResult.INVALID_CONFIG, assertDoesNotThrow(() -> mxSkillBad.cast(meta)));

        var mxOriginBad = new MxMathMechanic.MxOriginMechanic(
                variables(),
                new PinEngine(null),
                mockLineConfig(Map.of("type", "\"pin:shadow_print"))
        );
        assertEquals(SkillResult.INVALID_CONFIG, assertDoesNotThrow(() -> mxOriginBad.cast(meta)));
    }

    @Test
    void expiredOwnerPinFallsBackOnTheFirstRead() {
        AtomicLong now = new AtomicLong(1_000);
        var pins = new PinEngine(java.util.logging.Logger.getAnonymousLogger(), now::get);
        var owner = UUID.randomUUID();
        var other = UUID.randomUUID();
        pins.setLocation("arena", "world", 10, 64, 0);
        pins.setLocationForOwner(owner, "arena", "world", 25, 64, 0, 50);
        pins.setLocationForOwner(other, "arena", "world", 50, 64, 0, 100);
        for (int elapsed : new int[]{49, 50, 51}) {
            now.set(1_000 + elapsed);
            for (int read = 0; read < 2; read++) {
                assertEquals(elapsed < 50 ? 25.0 : 10.0, pins.getLocationForOwner(owner, "arena").orElseThrow().x());
                assertEquals(50.0, pins.getLocationForOwner(other, "arena").orElseThrow().x());
            }
        }
    }

    @Test
    void awayVelocityPushesEveryTargetOutwardAndRejectsUndefinedDirections() {
        World world = mock(World.class);
        when(world.getName()).thenReturn("arena");
        Location center = new Location(world, 10, 64, 20);
        var data = mockMeta(world, UUID.randomUUID(), center, center);
        var velocity = new MxCommonMechanics.MxVelocityMechanic(variables(),
                mockLineConfig(Map.of("mode", "AWAY", "x", "0.65", "y", "0.28")));
        for (int[] offset : new int[][]{{1,0}, {-1,0}, {0,1}, {0,-1}, {3,4}, {0,0}}) {
            var victim = mock(Entity.class);
            var target = mock(AbstractEntity.class);
            when(target.getBukkitEntity()).thenReturn(victim);
            when(target.getUniqueId()).thenReturn(UUID.randomUUID());
            when(victim.getWorld()).thenReturn(world);
            var loc = center.clone().add(offset[0], 2, offset[1]);
            when(victim.getLocation()).thenAnswer(inv -> loc.clone());
            var result = velocity.castAtEntity(data, target);
            double distance = Math.hypot(offset[0], offset[1]);
            if (distance == 0) {
                assertEquals(SkillResult.CONDITION_FAILED, result);
                verify(victim, never()).setVelocity(any());
                continue;
            }
            assertEquals(SkillResult.SUCCESS, result);
            var captured = ArgumentCaptor.forClass(org.bukkit.util.Vector.class);
            verify(victim).setVelocity(captured.capture());
            var out = captured.getValue();
            assertEquals(.65 * offset[0] / distance, out.getX(), 1e-8);
            assertEquals(.65 * offset[1] / distance, out.getZ(), 1e-8);
            assertEquals(.28, out.getY(), 1e-8);
            when(victim.getWorld()).thenReturn(mock(World.class));
            assertEquals(SkillResult.INVALID_TARGET, velocity.castAtEntity(data, target));
            verify(victim, times(1)).setVelocity(any());
        }
    }

    @Test
    void pinEngineSupportsTtlExpiryOwnerIsolationAndGlobalFallback() {
        AtomicLong clock = new AtomicLong(10_000L);
        PinEngine engine = new PinEngine(null, clock::get);
        UUID playerA = UUID.randomUUID();
        UUID playerB = UUID.randomUUID();

        // Owner-scoped pins sharing the same name "shadow_print" remain isolated.
        engine.setLocationForOwner(playerA, "shadow_print", "world", 0.0, 64.0, 0.5, 5_000L);
        engine.setLocationForOwner(playerB, "shadow_print", "world", 100.0, 64.0, 100.0, 5_000L);
        assertEquals(2, engine.scopedCount());

        assertEquals(0.5, engine.getLocationForOwner(playerA, "shadow_print").orElseThrow().z(), 1e-9);
        assertEquals(100.0, engine.getLocationForOwner(playerB, "shadow_print").orElseThrow().z(), 1e-9);

        // Removing A's pin preserves B's pin.
        assertTrue(engine.removeForOwner(playerA, "shadow_print"));
        assertTrue(engine.getLocationForOwner(playerA, "shadow_print").isEmpty());
        assertEquals(100.0, engine.getLocationForOwner(playerB, "shadow_print").orElseThrow().z(), 1e-9);

        // Global pin still resolves for players without a scoped override.
        engine.setLocation(new PinDefinition.PinLocation("hub", "world", 5.0, 70.0, 5.0));
        assertEquals(5.0, engine.getLocationForOwner(playerA, "hub").orElseThrow().x(), 1e-9);

        // TTL boundary: valid at t=14999, expired at t=15000.
        clock.set(14_999L);
        assertTrue(engine.getLocationForOwner(playerB, "shadow_print").isPresent());
        clock.set(15_000L);
        assertTrue(engine.getLocationForOwner(playerB, "shadow_print").isEmpty());
        assertEquals(0, engine.scopedCount());

        // Cross-world sameWorld=true + onEmptyOrigin=CANCEL vs sameWorld=false.
        World worldA = mock(World.class);
        when(worldA.getName()).thenReturn("world");
        World worldNether = mock(World.class);
        when(worldNether.getName()).thenReturn("world_nether");
        engine.setLocationForOwner(playerA, "nether_pin", "world_nether", 10, 64, 10, 0L);
        Entity caster = mock(Entity.class);
        when(caster.getWorld()).thenReturn(worldA);
        when(caster.getLocation()).thenReturn(new Location(worldA, 0, 64, 0));

        var strictProvider = OriginResolver.fromPinEngine(engine, worldNether, playerA);
        OriginSpec sameWorldSpec = OriginSpec.parse("pin:nether_pin", null, 0, 0, 0, 0, 0, 0, "FIRST", "CANCEL", true);
        assertTrue(OriginResolver.resolveAll(sameWorldSpec, new Location(worldA, 0, 64, 0), caster, null, null, strictProvider).isEmpty());

        OriginSpec anyWorldSpec = OriginSpec.parse("pin:nether_pin", null, 0, 0, 0, 0, 0, 0, "FIRST", "CANCEL", false);
        var resolvedOther = OriginResolver.resolveAll(anyWorldSpec, new Location(worldA, 0, 64, 0), caster, null, null, strictProvider);
        assertEquals(1, resolvedOther.size());
        assertEquals(10.0, resolvedOther.get(0).getX(), 1e-9);
    }

    @Test
    void shadowTeleportAndRecallRoundTripHonorsQuotedOriginWithinTolerance() {
        AtomicLong clock = new AtomicLong(1_000L);
        PinEngine pinEngine = new PinEngine(null, clock::get);
        VariableStore store = new VariableStore();
        VariableResolver resolver = new VariableResolver(ExpressionEngine.defaultEngine(), store, null);
        MetaSkillParameterService paramService = new MetaSkillParameterService(resolver);
        paramService.setPinEngine(pinEngine);
        WeaponSkillEngine weaponEngine = new WeaponSkillEngine(
                new WeaponRegistry(null, null), new WeaponCooldownManager(clock::get), store, false);

        World world = mock(World.class);
        when(world.getName()).thenReturn("world");
        UUID playerId = UUID.randomUUID();
        Player player = mock(Player.class);
        when(player.getUniqueId()).thenReturn(playerId);
        when(player.getWorld()).thenReturn(world);
        Location startLoc = new Location(world, 0.0, 64.0, 0.50);
        Location dashedLoc = new Location(world, 0.0, 64.0, 10.53);
        when(player.getLocation()).thenReturn(startLoc.clone());

        SkillMetadata castMeta = mockMeta(world, playerId, startLoc, startLoc);
        when(castMeta.getCaster().getEntity().getBukkitEntity()).thenReturn(player);

        // 1. Place shadow_print PIN at (0, 64, 0.50) and enter MARKED form.
        var pinSet = new MxPinMechanic(pinEngine, mockLineConfig(Map.of("id", "shadow_print")));
        assertEquals(SkillResult.SUCCESS, pinSet.cast(castMeta));
        weaponEngine.setFormRaw(playerId, "shadowmancer_form", "MARKED");
        assertEquals("MARKED", weaponEngine.getForm(playerId, "shadowmancer_form", "NORMAL"));

        // 2. Simulate blink/dash to (0, 64, 10.53) and Recall via mxSkill with quoted origin="pin:shadow_print".
        when(player.getLocation()).thenReturn(dashedLoc.clone());
        SkillMetadata recallMeta = mockMeta(world, playerId, dashedLoc, dashedLoc);
        when(recallMeta.getCaster().getEntity().getBukkitEntity()).thenReturn(player);

        Skill returnSkill = mock(Skill.class);
        when(returnSkill.isUsable(any())).thenReturn(true);
        AtomicReference<SkillMetadata> receivedChildMeta = new AtomicReference<>();
        doAnswer(inv -> {
            receivedChildMeta.set(inv.getArgument(0));
            return null;
        }).when(returnSkill).execute(any());

        SkillExecutor skillMgr = mock(SkillExecutor.class);
        when(skillMgr.getSkill("Shadowmancer_ShadowTeleport_Return")).thenReturn(Optional.of(returnSkill));
        MythicBukkit mythic = mock(MythicBukkit.class);
        when(mythic.getSkillManager()).thenReturn(skillMgr);

        try (var mythicStatic = mockStatic(MythicBukkit.class);
             var adapterStatic = mockStatic(BukkitAdapter.class)) {
            mythicStatic.when(MythicBukkit::inst).thenReturn(mythic);
            adapterStatic.when(() -> BukkitAdapter.adapt(any(AbstractLocation.class))).thenAnswer(inv -> {
                AbstractLocation al = inv.getArgument(0);
                return new Location(world, al.getX(), al.getY(), al.getZ(), al.getYaw(), al.getPitch());
            });
            adapterStatic.when(() -> BukkitAdapter.adapt(any(Location.class))).thenAnswer(inv -> {
                Location l = inv.getArgument(0);
                AbstractWorld aw = mock(AbstractWorld.class);
                when(aw.getName()).thenReturn(l.getWorld() != null ? l.getWorld().getName() : "world");
                return new AbstractLocation(aw, l.getX(), l.getY(), l.getZ(), l.getYaw(), l.getPitch());
            });

            var recallMechanic = new MxSkillMechanic(
                    paramService,
                    resolver,
                    mockLineConfig(Map.of(
                            "skill", "Shadowmancer_ShadowTeleport_Return",
                            "origin", "\"pin:shadow_print\"",
                            "onEmptyOrigin", "CANCEL"
                    ))
            );
            assertEquals(SkillResult.SUCCESS, recallMechanic.cast(recallMeta));
            SkillMetadata childMeta = receivedChildMeta.get();
            assertNotNull(childMeta);

            // 3. Teleport back using fromOrigin=true; verify within 0.2 blocks of (0, 64, 0.50).
            var teleport = new MxCommonMechanics.MxTeleportMechanic(
                    resolver,
                    mockLineConfig(Map.of("x", "0", "y", "0", "z", "0", "relative", "true", "fromOrigin", "true"))
            );
            assertEquals(SkillResult.SUCCESS, teleport.cast(childMeta));
            ArgumentCaptor<Location> tpCaptor = ArgumentCaptor.forClass(Location.class);
            verify(player).teleport(tpCaptor.capture());
            assertTrue(tpCaptor.getValue().distance(startLoc) <= 0.2,
                    "Recall landed too far from start: " + tpCaptor.getValue());

            // 4. Remove PIN and return form to NORMAL; subsequent Recall cancels cleanly.
            var pinRemove = new MxPinMechanic(pinEngine, mockLineConfig(Map.of("id", "shadow_print", "remove", "true")));
            assertEquals(SkillResult.SUCCESS, pinRemove.cast(childMeta));
            weaponEngine.setFormRaw(playerId, "shadowmancer_form", "NORMAL");

            assertTrue(pinEngine.getLocationForOwner(playerId, "shadow_print").isEmpty());
            assertEquals("NORMAL", weaponEngine.getForm(playerId, "shadowmancer_form", "NORMAL"));
            assertEquals(SkillResult.CONDITION_FAILED, recallMechanic.cast(recallMeta));
        }
    }

    @Test
    void validatorChecksOriginSyntaxParityForQuotedUnquotedAndMalformed(@TempDir Path root) throws IOException {
        Path skillsDir = root.resolve("MythicMobs/Skills");
        Files.createDirectories(skillsDir);
        Files.writeString(skillsDir.resolve("OriginTest.yml"), """
                TargetSkill:
                  Skills:
                    - mxParticle{particle=SMOKE} @self
                ValidOrigins:
                  Skills:
                    - mxSkill{skill=TargetSkill;origin="pin:shadow_print";onEmptyOrigin=CANCEL} @self
                    - mxSkill{skill=TargetSkill;origin=pin:shadow_print;onEmptyOrigin=CANCEL} @self
                    - mxOrigin{type=<mx.var.dynamic_origin>} @self
                BadOrigins:
                  Skills:
                    - mxSkill{skill=TargetSkill;origin="pin:shadow_print;onEmptyOrigin=CANCEL} @self
                    - mxOrigin{type=nonsense_type} @self
                """);

        var report = validator().validateDirectory(root);
        assertEquals(2, report.errors().size(), "Expected exactly 2 origin errors, got: " + report.errors());
        assertTrue(report.errors().stream().allMatch(e -> e.message().contains("BadOrigins")));
    }
}
