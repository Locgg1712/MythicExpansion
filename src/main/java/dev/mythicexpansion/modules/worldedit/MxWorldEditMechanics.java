package dev.mythicexpansion.modules.worldedit;

import dev.mythicexpansion.core.config.PluginConfig;
import dev.mythicexpansion.core.integration.MythicMobsContextBuilder;
import dev.mythicexpansion.core.integration.WorldEditBridge;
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
import io.lumine.mythic.bukkit.BukkitAdapter;
import org.bukkit.Location;

import java.io.File;
import java.nio.file.Path;
import java.util.UUID;
import java.util.logging.Logger;

/**
 * WorldEdit / FAWE mechanics: {@code mxPasteSchematic} ({@code mxFawePaste}, {@code mxWePaste})
 * and {@code mxWeReplace} ({@code mxWorldEditReplace}).
 */
public final class MxWorldEditMechanics {

    private MxWorldEditMechanics() {}

    public static final class MxPasteSchematicMechanic implements ITargetedLocationSkill, ITargetedEntitySkill, INoTargetSkill {

        private final WorldEditBridge bridge;
        private final WorldEditOperationLimiter limiter;
        private final VariableResolver variableResolver;
        private final PluginConfig pluginConfig;
        private final Logger logger;

        private final String schematicExpr;
        private final int rotation;
        private final boolean ignoreAir;
        private final double ox;
        private final double oy;
        private final double oz;

        public MxPasteSchematicMechanic(
                WorldEditBridge bridge,
                WorldEditOperationLimiter limiter,
                VariableResolver variableResolver,
                PluginConfig pluginConfig,
                Logger logger,
                MythicLineConfig config
        ) {
            this.bridge = bridge;
            this.limiter = limiter;
            this.variableResolver = variableResolver;
            this.pluginConfig = pluginConfig;
            this.logger = logger;
            this.schematicExpr = config.getString(new String[]{"schematic", "schem", "file", "s"}, "");
            this.rotation = config.getInteger(new String[]{"rotation", "rot", "r"}, 0);
            boolean pasteAir = config.getBoolean(new String[]{"pasteAir", "air", "a"}, false);
            boolean explicitIgnoreAir = config.getBoolean(new String[]{"ignoreAir", "ia"}, !pasteAir);
            this.ignoreAir = pasteAir ? false : explicitIgnoreAir;
            this.ox = config.getDouble(new String[]{"xOffset", "ox", "xo", "x"}, 0.0);
            this.oy = config.getDouble(new String[]{"yOffset", "oy", "yo", "y"}, 0.0);
            this.oz = config.getDouble(new String[]{"zOffset", "oz", "zo", "z"}, 0.0);
        }

        @Override
        public SkillResult cast(SkillMetadata data) {
            return data == null ? SkillResult.INVALID_TARGET : pasteAt(data, data.getOrigin());
        }

        @Override
        public SkillResult castAtEntity(SkillMetadata data, AbstractEntity target) {
            return target == null ? SkillResult.INVALID_TARGET : pasteAt(data, target.getLocation());
        }

        @Override
        public SkillResult castAtLocation(SkillMetadata data, AbstractLocation target) {
            return pasteAt(data, target);
        }

        private SkillResult pasteAt(SkillMetadata data, AbstractLocation target) {
            if (!bridge.isAvailable()) {
                return SkillResult.MISSING_COMPATIBILITY;
            }
            if (target == null || schematicExpr.isBlank()) {
                return SkillResult.INVALID_CONFIG;
            }
            UUID casterId = data != null && data.getCaster() != null && data.getCaster().getEntity() != null
                    ? data.getCaster().getEntity().getUniqueId()
                    : null;
            var check = limiter.validateAndAcquire(casterId, 0, 1);
            if (!check.allowed()) {
                logger.warning("[mxPasteSchematic] Blocked: " + check.reason());
                return SkillResult.CONDITION_FAILED;
            }

            VariableContext ctx = MythicMobsContextBuilder.fromSkillMetadata(data, null);
            String schemName = variableResolver.resolveString(schematicExpr, ctx).trim();
            File schemFile = resolveSchematicFile(pluginConfig.getSchematicsDirectory(), schemName);
            if (schemFile == null || !schemFile.isFile()) {
                logger.warning("[mxPasteSchematic] Schematic not found or invalid path: " + schemName);
                return SkillResult.INVALID_CONFIG;
            }

            Location loc = BukkitAdapter.adapt(target).clone().add(ox, oy, oz);
            boolean ok = bridge.pasteSchematic(
                    schemFile,
                    loc,
                    rotation,
                    ignoreAir,
                    pluginConfig.getMaxBlocksPerOperation(),
                    pluginConfig.isAllowFaweAsync()
            );
            return ok ? SkillResult.SUCCESS : SkillResult.ERROR;
        }

        /**
         * Safely resolves schematic path within schematics directory, preventing path traversal.
         */
        public static File resolveSchematicFile(String baseDirPath, String requestedName) {
            if (requestedName == null || requestedName.isBlank()) return null;
            Path base = Path.of(baseDirPath).toAbsolutePath().normalize();
            String[] candidates = requestedName.contains(".")
                    ? new String[]{requestedName}
                    : new String[]{requestedName + ".schem", requestedName + ".schematic"};
            for (String candidate : candidates) {
                Path resolved = base.resolve(candidate).normalize();
                if (!resolved.startsWith(base)) {
                    return null; // Path traversal rejected
                }
                File f = resolved.toFile();
                if (f.isFile()) {
                    return f;
                }
            }
            return null;
        }
    }

    public static final class MxWorldEditReplaceMechanic implements ITargetedLocationSkill, ITargetedEntitySkill, INoTargetSkill {

        private final WorldEditBridge bridge;
        private final WorldEditOperationLimiter limiter;
        private final VariableResolver variableResolver;
        private final PluginConfig pluginConfig;
        private final Logger logger;

        private final String radiusExpr;
        private final String dxExpr;
        private final String dyExpr;
        private final String dzExpr;
        private final String fromMask;
        private final String toPattern;

        public MxWorldEditReplaceMechanic(
                WorldEditBridge bridge,
                WorldEditOperationLimiter limiter,
                VariableResolver variableResolver,
                PluginConfig pluginConfig,
                Logger logger,
                MythicLineConfig config
        ) {
            this.bridge = bridge;
            this.limiter = limiter;
            this.variableResolver = variableResolver;
            this.pluginConfig = pluginConfig;
            this.logger = logger;
            this.radiusExpr = config.getString(new String[]{"radius", "r"}, "5");
            this.dxExpr = config.getString(new String[]{"dx", "xRadius", "rx"}, "");
            this.dyExpr = config.getString(new String[]{"dy", "yRadius", "ry"}, "");
            this.dzExpr = config.getString(new String[]{"dz", "zRadius", "rz"}, "");
            this.fromMask = config.getString(new String[]{"from", "mask", "m"}, "*");
            this.toPattern = config.getString(new String[]{"to", "block", "pattern", "b"}, "STONE");
        }

        @Override
        public SkillResult cast(SkillMetadata data) {
            return data == null ? SkillResult.INVALID_TARGET : replaceAt(data, data.getOrigin());
        }

        @Override
        public SkillResult castAtEntity(SkillMetadata data, AbstractEntity target) {
            return target == null ? SkillResult.INVALID_TARGET : replaceAt(data, target.getLocation());
        }

        @Override
        public SkillResult castAtLocation(SkillMetadata data, AbstractLocation target) {
            return replaceAt(data, target);
        }

        private SkillResult replaceAt(SkillMetadata data, AbstractLocation target) {
            if (!bridge.isAvailable()) {
                return SkillResult.MISSING_COMPATIBILITY;
            }
            if (target == null) {
                return SkillResult.INVALID_TARGET;
            }
            VariableContext ctx = MythicMobsContextBuilder.fromSkillMetadata(data, null);
            int radius = Math.max(0, variableResolver.resolveInt(radiusExpr, ctx, 5));
            int dx = dxExpr.isBlank() ? radius : Math.max(0, variableResolver.resolveInt(dxExpr, ctx, radius));
            int dy = dyExpr.isBlank() ? radius : Math.max(0, variableResolver.resolveInt(dyExpr, ctx, radius));
            int dz = dzExpr.isBlank() ? radius : Math.max(0, variableResolver.resolveInt(dzExpr, ctx, radius));
            int maxDim = Math.max(dx, Math.max(dy, dz));
            long volume = ((dx * 2L) + 1L) * ((dy * 2L) + 1L) * ((dz * 2L) + 1L);

            UUID casterId = data != null && data.getCaster() != null && data.getCaster().getEntity() != null
                    ? data.getCaster().getEntity().getUniqueId()
                    : null;
            var check = limiter.validateAndAcquire(casterId, maxDim, volume);
            if (!check.allowed()) {
                logger.warning("[mxWeReplace] Blocked: " + check.reason());
                return SkillResult.CONDITION_FAILED;
            }

            Location center = MythicMobsContextBuilder.adaptLocation(target);
            int affected = bridge.replaceBlocksCuboid(
                    center,
                    dx,
                    dy,
                    dz,
                    fromMask,
                    toPattern,
                    pluginConfig.getMaxBlocksPerOperation(),
                    pluginConfig.isAllowFaweAsync()
            );
            return affected > 0 ? SkillResult.SUCCESS : SkillResult.ERROR;
        }
    }
}
