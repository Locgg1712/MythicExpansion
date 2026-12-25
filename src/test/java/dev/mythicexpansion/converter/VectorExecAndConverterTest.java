package dev.mythicexpansion.converter;

import dev.mythicexpansion.modules.converter.PackConverterEngine;
import dev.mythicexpansion.modules.math.ExpressionEngine;
import dev.mythicexpansion.modules.math.VectorMathEngine;
import dev.mythicexpansion.modules.skill.MxExecMechanic;
import dev.mythicexpansion.modules.variable.VariableContext;
import dev.mythicexpansion.modules.variable.VariableResolver;
import dev.mythicexpansion.modules.variable.VariableStore;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

class VectorExecAndConverterTest {

    @Test
    void vectorMathEngineProducesOrthonormalBasisAndRotations() {
        VectorMathEngine.Vec3 fwd = VectorMathEngine.forward(0.0, 0.0);
        VectorMathEngine.Vec3 right = VectorMathEngine.right(0.0);
        VectorMathEngine.Vec3 up = VectorMathEngine.up(0.0, 0.0);

        assertEquals(0.0, fwd.x(), 1e-9);
        assertEquals(0.0, fwd.y(), 1e-9);
        assertEquals(1.0, fwd.z(), 1e-9);

        assertEquals(-1.0, right.x(), 1e-9);
        assertEquals(0.0, right.y(), 1e-9);
        assertEquals(0.0, right.z(), 1e-9);

        assertEquals(0.0, up.x(), 1e-9);
        assertEquals(1.0, up.y(), 1e-9);
        assertEquals(0.0, up.z(), 1e-9);

        // Orthogonality checks at arbitrary orientation
        VectorMathEngine.Vec3 f2 = VectorMathEngine.forward(37.0, -22.0);
        VectorMathEngine.Vec3 r2 = VectorMathEngine.right(37.0);
        VectorMathEngine.Vec3 u2 = VectorMathEngine.up(37.0, -22.0);
        assertEquals(0.0, f2.dot(r2), 1e-9);
        assertEquals(0.0, f2.dot(u2), 1e-9);
        assertEquals(0.0, r2.dot(u2), 1e-9);
        assertEquals(1.0, f2.length(), 1e-9);
        assertEquals(1.0, r2.length(), 1e-9);
        assertEquals(1.0, u2.length(), 1e-9);

        // Rotate (1, 0, 0) by 90 deg around Y -> (0, 0, -1)
        VectorMathEngine.Vec3 rot = VectorMathEngine.rotateY(1.0, 0.0, 0.0, 90.0);
        assertEquals(0.0, rot.x(), 1e-9);
        assertEquals(0.0, rot.y(), 1e-9);
        assertEquals(-1.0, rot.z(), 1e-9);

        assertEquals(-170.0, VectorMathEngine.normalizeAngle(190.0), 1e-9);
        assertEquals(170.0, VectorMathEngine.normalizeAngle(-190.0), 1e-9);
        assertEquals(-180.0, VectorMathEngine.normalizeAngle(180.0), 1e-9);
    }

    @Test
    void mxExecResolvesVectorsAnglesBooleansAndMathExpressions() {
        ExpressionEngine expr = ExpressionEngine.defaultEngine();
        VariableStore store = new VariableStore();
        store.setGlobal("power", 4);
        VariableResolver resolver = new VariableResolver(expr, store, null);
        VariableContext ctx = VariableContext.empty();

        String template = "velocity{v=<mx.vec.forward>;rot=<mx.vec.rotate.1,0,0,90>;yaw=<mx.angle.yaw>;crit=<mx.bool.1>;dmg=$[5*<global.var.power>]}";
        String resolved = MxExecMechanic.resolveLine(template, resolver, ctx, 190.0, -15.0);

        assertTrue(resolved.contains("rot=0,0,-1"), "Expected rotated vector in: " + resolved);
        assertTrue(resolved.contains("yaw=-170"), "Expected normalized yaw in: " + resolved);
        assertTrue(resolved.contains("crit=true"), "Expected boolean token in: " + resolved);
        assertTrue(resolved.contains("dmg=20"), "Expected evaluated math expression in: " + resolved);
        assertFalse(resolved.contains("<mx.vec.forward>"), "Expected forward vector substituted in: " + resolved);

        String falseBool = MxExecMechanic.resolveLine("flag=<mx.bool.0>", resolver, ctx, 0.0, 0.0);
        assertEquals("flag=false", falseBool);
    }

    @Test
    void packConverterRewritesPremiumLinesAndPreservesComments() {
        assertFalse(PackConverterEngine.convertLine("  # - chainmissile{bounces=3}").changed());

        var chain = PackConverterEngine.convertLine("  - chainmissile{bounces=3;range=12} @target");
        assertTrue(chain.changed());
        assertEquals("  - mxChainMissile{bounces=3;range=12} @target", chain.convertedLine());

        var rt = PackConverterEngine.convertLine("  - raytrace{distance=16}");
        assertEquals("  - mxRaytrace{distance=16}", rt.convertedLine());

        var rtt = PackConverterEngine.convertLine("  - raytraceto{distance=16}");
        assertEquals("  - mxRaytraceTo{distance=16}", rtt.convertedLine());

        var orb = PackConverterEngine.convertLine("  - orbital{points=4;stopConditions=health<10}");
        assertEquals("  - mxOrbital{points=4;stopConditions=health<10}", orb.convertedLine());

        var msl = PackConverterEngine.convertLine("  - missile{v=1.5;bounce=2}");
        assertEquals("  - mxMissile{v=1.5;bounce=2}", msl.convertedLine());

        var prj = PackConverterEngine.convertLine("  - projectile{v=1.2;hitConditions=isPlayer}");
        assertEquals("  - mxProjectile{v=1.2;hitConditions=isPlayer}", prj.convertedLine());

        var dmg = PackConverterEngine.convertLine("  - damage{amount=10;element=AMETHYST}");
        assertEquals("  - mxDamage{amount=10;element=AMETHYST}", dmg.convertedLine());

        var onDmg = PackConverterEngine.convertLine("  - ondamaged{multiplier=1.5}");
        assertEquals("  - mxOnDamaged{multiplier=1.5}", onDmg.convertedLine());

        var model = PackConverterEngine.convertLine("  - model{mid=amethyst_slash}");
        assertTrue(model.changed());
        assertEquals("  - mxVfx{model=amethyst_slash;duration=40}", model.convertedLine());
        assertTrue(model.note().contains("MANUAL REVIEW"));

        var state = PackConverterEngine.convertLine("  - state{s=slash_1}");
        assertFalse(state.changed());
        assertTrue(state.note().contains("MANUAL REVIEW"));

        var eir = PackConverterEngine.convertLine("  - effect:particles @EIR{r=6;conditions=[stance=rage;distance<5]}");
        assertTrue(eir.changed());
        assertTrue(eir.convertedLine().contains("@mxEntitiesInRadius{"), "Actual: " + eir.convertedLine());
        assertTrue(eir.convertedLine().contains("conditions=\"stance=rage AND distance<5\""), "Actual: " + eir.convertedLine());

        var particle = PackConverterEngine.convertLine("  - particle{amount=$[2*3]} @self");
        assertTrue(particle.changed());
        assertEquals("  - mxParticle{amount=$[2*3]} @self", particle.convertedLine());

        var wrapped = PackConverterEngine.convertLine("  - lightning{damage=$[2*3]} @self");
        assertTrue(wrapped.changed());
        assertEquals("  - mxExec{line=\"lightning{damage=$[2*3]}\"} @self", wrapped.convertedLine());
    }

    @Test
    void convertDirectoryIsNonDestructiveAndEmitsReport(@TempDir Path tempDir) throws IOException {
        Path srcDir = tempDir.resolve("input_pack");
        Path outDir = tempDir.resolve("output_pack");
        Files.createDirectories(srcDir.resolve("Skills"));
        Path skillFile = srcDir.resolve("Skills/amethyst.yml");
        String originalContent = """
                AmethystCast:
                  Skills:
                  - chainmissile{bounces=3} @target
                  - model{mid=amethyst_domain}
                  - state{s=open}
                """;
        Files.writeString(skillFile, originalContent, StandardCharsets.UTF_8);

        PackConverterEngine converter = new PackConverterEngine();
        PackConverterEngine.DirectoryConversionSummary summary = converter.convertDirectory(srcDir, outDir);

        assertEquals(1, summary.filesScanned());
        assertEquals(1, summary.filesWritten());
        assertEquals(2, summary.linesConverted());
        assertEquals(2, summary.manualReviewCount());

        // Original file MUST remain untouched
        assertEquals(originalContent, Files.readString(skillFile, StandardCharsets.UTF_8));

        // Converted file & report exist
        Path convertedFile = outDir.resolve("Skills/amethyst.yml");
        assertTrue(Files.exists(convertedFile));
        String convertedText = Files.readString(convertedFile, StandardCharsets.UTF_8);
        assertTrue(convertedText.contains("mxChainMissile{bounces=3}"));
        assertTrue(convertedText.contains("mxVfx{model=amethyst_domain;duration=40}"));

        assertTrue(Files.exists(summary.reportPath()));
        String reportText = Files.readString(summary.reportPath(), StandardCharsets.UTF_8);
        assertTrue(reportText.contains("MANUAL REVIEW"));
        assertTrue(reportText.contains("Lines converted: **2**"));
    }
}
