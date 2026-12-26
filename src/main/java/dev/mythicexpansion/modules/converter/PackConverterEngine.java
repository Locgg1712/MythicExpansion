package dev.mythicexpansion.modules.converter;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/**
 * Non-destructive YAML pack converter translating MythicMobs Premium + ModelEngine skill/mob lines
 * into MythicMobs Free + MythicExpansion ({@code mx*}) + BetterModel equivalents, emitting a
 * detailed {@code MIGRATION_REPORT.md} without ever modifying source files.
 */
public final class PackConverterEngine {

    public record LineConversionResult(String convertedLine, boolean changed, String note) {}

    public record DirectoryConversionSummary(
            Path sourceDir,
            Path outputDir,
            int filesScanned,
            int filesWritten,
            int linesConverted,
            int manualReviewCount,
            Path reportPath
    ) {}

    private static final Pattern SKILL_LINE_PATTERN = Pattern.compile("^(\\s*-\\s*)([A-Za-z0-9_]+)(\\{[^}]*\\})?(.*)$");
    private static final Pattern EIR_COND_PATTERN = Pattern.compile(
            "@(?:EIR|EntitiesInRadius)\\{([^}]*?)conditions=\\[([^\\]]+)]([^}]*)}", Pattern.CASE_INSENSITIVE
    );
    private static final Pattern INLINE_MATH_PATTERN = Pattern.compile("(\\$\\[[^]]+]|<[^>]+>\\s*[*/+\\-]|\\b(?:sin|cos|tan|sqrt|floor|ceil|round|clamp)\\()", Pattern.CASE_INSENSITIVE);
    private static final Pattern RAY_DISTANCE = Pattern.compile("(?i)([{;]\\s*)d(?=\\s*=)");
    private static final Pattern RAY_RANGE = Pattern.compile("(?i)[{;]\\s*(?:maxDistance|distance|range|maxRange|md|r)\\s*=");
    private static final Pattern NESTED_FILTER = Pattern.compile("(?i)conditions\\s*=\\s*\\[\\s*-");
    private static final Pattern SKILL_PARAMETER = Pattern.compile("(?i)<skill\\.[\\w-]+>|^-\\s*(?:meta)?skill\\{[^}]*;\\s*(?!s=|skill=|origin=|cooldown=|delay=)[\\w-]+\\s*=");
    private static final Pattern CHAIN_EXTRA = Pattern.compile("(?i)[{;]\\s*(?:ot|onTick|onTickSkill|v|velocity|oh|onHit|onHitSkill)\\s*=");
    private static final Pattern MODEL_MID_PATTERN = Pattern.compile("\\b(?:mid|model)=([A-Za-z0-9_\\-:]+)", Pattern.CASE_INSENSITIVE);

    /**
     * Converts a single MythicMobs YAML line safely, preserving indentation and comments.
     */
    public static LineConversionResult convertLine(String rawLine) {
        if (rawLine == null || rawLine.isBlank()) {
            return new LineConversionResult(rawLine == null ? "" : rawLine, false, null);
        }
        String trimmed = rawLine.trim();
        if (trimmed.startsWith("#")) {
            return new LineConversionResult(rawLine, false, null);
        }

        // Do not silently broaden a target set or drop parameters the line converter cannot translate.
        if (trimmed.startsWith("-") && (trimmed.contains("?@") || NESTED_FILTER.matcher(trimmed).find())) {
            return review(rawLine, "translate target conditions before use");
        }
        if (trimmed.startsWith("-") && SKILL_PARAMETER.matcher(trimmed).find()) {
            return review(rawLine, "check parameter binding in both caller and child skill");
        }

        String line = rawLine;
        boolean changed = false;
        List<String> notes = new ArrayList<>();

        // 1. Inline targeter conditions (@EIR / @EntitiesInRadius)
        Matcher eir = EIR_COND_PATTERN.matcher(line);
        if (eir.find()) {
            String before = eir.group(1).trim();
            String cond = eir.group(2).trim().replace(";", " AND ");
            String after = eir.group(3).trim();
            String joined = String.join(";", Stream.of(before, "conditions=\"" + cond + "\"", after)
                    .filter(s -> !s.isBlank())
                    .map(s -> s.replaceAll("^;+|;+$", ""))
                    .toList());
            line = eir.replaceFirst(Matcher.quoteReplacement("@mxEntitiesInRadius{" + joined + "}"));
            changed = true;
            notes.add("targeter @EIR conditions -> @mxEntitiesInRadius");
        }

        // 1b. @bound / @bounds targeter -> @mxBound
        Pattern boundPattern = Pattern.compile("@(?:bounds?|BOUND|BOUNDS)\\b(?=\\{|\\s|$)");
        Matcher bm = boundPattern.matcher(line);
        if (bm.find()) {
            line = bm.replaceAll("@mxBound");
            changed = true;
            notes.add("targeter @bound -> @mxBound");
        }

        // 2. Skill mechanic line rewrites
        Matcher m = SKILL_LINE_PATTERN.matcher(line);
        if (m.matches()) {
            String prefix = m.group(1);
            String mech = m.group(2);
            String args = m.group(3) != null ? m.group(3) : "";
            String tail = m.group(4) != null ? m.group(4) : "";
            String lowerMech = mech.toLowerCase(Locale.ROOT);
            String lowerArgs = args.toLowerCase(Locale.ROOT);

            if (lowerMech.equals("raytrace") || lowerMech.equals("raytraceto")) {
                if ((args.isEmpty() && tail.stripLeading().startsWith("{")) || args.indexOf('{', 1) >= 0) {
                    return review(rawLine, "nested or incomplete raytrace arguments");
                }
                // Native d = distance, whereas d on an existing mxRaytrace means damage.
                var distance = RAY_DISTANCE.matcher(args);
                if (distance.find()) {
                    if (distance.find() || RAY_RANGE.matcher(args).find() || args.contains("\"") || args.contains("'")) {
                        return review(rawLine, "ambiguous raytrace distance");
                    }
                    args = distance.replaceFirst("$1maxDistance");
                }
            }
            String replacedMech = null;
            if (lowerMech.equals("chainmissile") || lowerMech.equals("cmi")) {
                replacedMech = "mxChainMissile";
                if (CHAIN_EXTRA.matcher(args).find()) {
                    notes.add("MANUAL REVIEW: check missile velocity, tick callbacks and onHit damage");
                }
            } else if (lowerMech.equals("raytraceto")) {
                replacedMech = "mxRaytraceTo";
            } else if (lowerMech.equals("raytrace")) {
                replacedMech = "mxRaytrace";
            } else if (lowerMech.equals("showdialog") || lowerMech.equals("dialog")) {
                replacedMech = "mxDialog";
            } else if (lowerMech.equals("opencustommenu") || lowerMech.equals("custommenu")) {
                replacedMech = "mxOpenMenu";
            } else if (lowerMech.equals("aura") || lowerMech.equals("terminable")) {
                replacedMech = "mxAura";
            } else if (lowerMech.equals("metavariableskill")) {
                replacedMech = "mxVarSkill";
            } else if (lowerMech.equals("gotolocationconditional")) {
                replacedMech = "mxGoToIf";
            } else if (lowerMech.equals("meleeattackconditional")) {
                replacedMech = "mxMeleeIf";
            } else if (lowerMech.equals("arrowattackconditional")) {
                replacedMech = "mxArrowIf";
            } else if (lowerMech.equals("bowattackconditional")) {
                replacedMech = "mxBowIf";
            } else if (lowerMech.equals("crossbowattackconditional")) {
                replacedMech = "mxCrossbowIf";
            } else if (lowerMech.equals("movewithinconditional")) {
                replacedMech = "mxMoveWithinIf";
            } else if (lowerMech.equals("bullet")) {
                replacedMech = "mxBullet";
            } else if (lowerMech.equals("camera") || lowerMech.equals("cinematic")) {
                replacedMech = "mxCamera";
            } else if (lowerMech.equals("pin")) {
                replacedMech = "mxPin";
            } else if (lowerMech.equals("heal") && (lowerArgs.contains("origin=@") || hasInlineMath(args))) {
                replacedMech = "mxHeal";
            } else if (lowerMech.equals("potion") && (lowerArgs.contains("origin=@") || hasInlineMath(args))) {
                replacedMech = "mxPotion";
            } else if (lowerMech.equals("particle") && (lowerArgs.contains("origin=@") || hasInlineMath(args))) {
                replacedMech = "mxParticle";
            } else if (lowerMech.equals("sound") && (lowerArgs.contains("origin=@") || hasInlineMath(args))) {
                replacedMech = "mxSound";
            } else if (lowerMech.equals("teleport") && (lowerArgs.contains("origin=@") || hasInlineMath(args))) {
                replacedMech = "mxTeleport";
            } else if (lowerMech.equals("velocity") && (lowerArgs.contains("origin=@") || hasInlineMath(args))) {
                replacedMech = "mxVelocity";
            } else if ((lowerMech.equals("skill") || lowerMech.equals("metaskill"))
                    && (lowerArgs.contains("origin=@") || hasInlineMath(args))) {
                replacedMech = "mxSkill";
            } else if (lowerMech.equals("wepaste") || lowerMech.equals("pasteschematic") || lowerMech.equals("fawepaste")) {
                replacedMech = "mxPasteSchematic";
            } else if (lowerMech.equals("wereplace") || lowerMech.equals("worldeditreplace")) {
                replacedMech = "mxWeReplace";
            } else if (lowerMech.equals("orbital") && (lowerArgs.contains("stopconditions") || lowerArgs.contains("hitconditions"))) {
                replacedMech = "mxOrbital";
            } else if (lowerMech.equals("missile") && hasPremiumProjectileArg(lowerArgs)) {
                replacedMech = "mxMissile";
            } else if (lowerMech.equals("projectile") && hasPremiumProjectileArg(lowerArgs)) {
                replacedMech = "mxProjectile";
            } else if (lowerMech.equals("damage") && (lowerArgs.contains("element=") || lowerArgs.contains("type=")
                    || lowerArgs.contains("bonusdamage=") || lowerArgs.contains("tags=") || hasInlineMath(args))) {
                replacedMech = "mxDamage";
            } else if (lowerMech.equals("ondamaged") && (lowerArgs.contains("element=") || lowerArgs.contains("multiplier=") || lowerArgs.contains("modifier="))) {
                replacedMech = "mxOnDamaged";
            } else if (lowerMech.equals("model")) {
                Matcher mid = MODEL_MID_PATTERN.matcher(args);
                String modelId = mid.find() ? mid.group(1) : "unknown_model";
                notes.add("MANUAL REVIEW: ModelEngine model{" + modelId + "} -> verify BetterModel bone/anim name");
                return new LineConversionResult(prefix + "mxVfx{model=" + modelId + ";duration=40}" + tail, true,
                        String.join("; ", notes));
            } else if (lowerMech.equals("state")) {
                notes.add("MANUAL REVIEW: ModelEngine state{} animation call -> bind to mxVfx{model=...;anim=...}");
                return new LineConversionResult(line, changed, String.join("; ", notes));
            } else if (!lowerMech.startsWith("mx") && (lowerArgs.contains("origin=@") || hasInlineMath(args))) {
                String inner = (mech + args).replace("\"", "\\\"");
                notes.add("wrapped built-in mechanic with inline math/origin into mxExec");
                return new LineConversionResult(prefix + "mxExec{line=\"" + inner + "\"}" + tail, true,
                        String.join("; ", notes));
            }

            if (replacedMech != null) {
                line = prefix + replacedMech + args + tail;
                changed = true;
                notes.add(mech + " -> " + replacedMech);
            }
        }

        return new LineConversionResult(line, changed, notes.isEmpty() ? null : String.join("; ", notes));
    }

    private static LineConversionResult review(String original, String reason) {
        return new LineConversionResult(original, false, "MANUAL REVIEW: " + reason);
    }

    /**
     * Pure testable helper rewriting {@code MythicMobsPremium} dependency references in a converted
     * copy of {@code packinfo.yml} to {@code MythicExpansion} (never mutates original files).
     */
    public static String convertPackInfoContent(String raw) {
        if (raw == null || raw.isEmpty()) {
            return "";
        }
        return raw.replaceAll("(?i)\\bMythicMobsPremium\\b", "MythicExpansion");
    }

    /**
     * Converts all {@code .yml} / {@code .yaml} files in {@code sourceDir} into {@code outputDir}
     * non-destructively and generates {@code MIGRATION_REPORT.md}.
     */
    public DirectoryConversionSummary convertDirectory(Path sourceDir, Path outputDir) throws IOException {
        if (sourceDir == null || !Files.isDirectory(sourceDir)) {
            throw new IOException("Source directory does not exist: " + sourceDir);
        }
        Files.createDirectories(outputDir);
        int filesScanned = 0;
        int filesWritten = 0;
        int linesConverted = 0;
        int manualReview = 0;
        List<String> reportLines = new ArrayList<>();
        reportLines.add("# MythicExpansion Pack Migration Report");
        reportLines.add("");
        reportLines.add("- **Source:** `" + sourceDir.toAbsolutePath() + "`");
        reportLines.add("- **Output:** `" + outputDir.toAbsolutePath() + "`");
        reportLines.add("");
        reportLines.add("| File | Line | Action |");
        reportLines.add("| :--- | ---: | :--- |");

        try (Stream<Path> walk = Files.walk(sourceDir)) {
            List<Path> yamlFiles = walk
                    .filter(Files::isRegularFile)
                    .filter(p -> {
                        String n = p.getFileName().toString().toLowerCase(Locale.ROOT);
                        return n.endsWith(".yml") || n.endsWith(".yaml");
                    })
                    .sorted()
                    .toList();

            for (Path src : yamlFiles) {
                filesScanned++;
                Path rel = sourceDir.relativize(src);
                Path dst = outputDir.resolve(rel);
                Files.createDirectories(dst.getParent());

                String fileNameLower = src.getFileName().toString().toLowerCase(Locale.ROOT);
                if (fileNameLower.equals("packinfo.yml") || fileNameLower.equals("packinfo.yaml")) {
                    String original = Files.readString(src, StandardCharsets.UTF_8);
                    String updated = convertPackInfoContent(original);
                    if (!original.equals(updated)) {
                        linesConverted++;
                        reportLines.add("| `" + rel + "` | 1 | packinfo dependency `MythicMobsPremium` -> `MythicExpansion` (converted copy only) |");
                    }
                    Files.writeString(dst, updated, StandardCharsets.UTF_8);
                    filesWritten++;
                    continue;
                }

                List<String> inLines = Files.readAllLines(src, StandardCharsets.UTF_8);
                List<String> outLines = new ArrayList<>(inLines.size());
                for (int i = 0; i < inLines.size(); i++) {
                    LineConversionResult res = convertLine(inLines.get(i));
                    outLines.add(res.convertedLine());
                    if (res.changed()) {
                        linesConverted++;
                    }
                    if (res.note() != null) {
                        if (res.note().contains("MANUAL REVIEW")) {
                            manualReview++;
                        }
                        reportLines.add("| `" + rel + "` | " + (i + 1) + " | " + res.note() + " |");
                    }
                }
                Files.write(dst, outLines, StandardCharsets.UTF_8);
                filesWritten++;
                String baseName = fileNameLower.replaceAll("\\.ya?ml$", "");
                int extracted = extractInlineSections(String.join("\n", outLines), outputDir, baseName);
                if (extracted > 0) {
                    reportLines.add("| `" + rel + "` | — | Extracted " + extracted + " inline section(s) into `extracted/` |");
                }
            }
        }

        reportLines.add("");
        reportLines.add("## Summary");
        reportLines.add("- Files scanned: **" + filesScanned + "**");
        reportLines.add("- Files written: **" + filesWritten + "**");
        reportLines.add("- Lines converted: **" + linesConverted + "**");
        reportLines.add("- Manual review items: **" + manualReview + "**");

        Path reportPath = outputDir.resolve("MIGRATION_REPORT.md");
        Files.write(reportPath, reportLines, StandardCharsets.UTF_8);
        return new DirectoryConversionSummary(sourceDir, outputDir, filesScanned, filesWritten, linesConverted, manualReview, reportPath);
    }

    public record PreviewFileDiff(
            String relativePath,
            int linesChanged,
            List<String> sampleDiffs,
            int manualReviews
    ) {}

    public record PreviewSummary(
            int filesScanned,
            int filesWithChanges,
            int totalLinesChanged,
            int manualReviews,
            List<PreviewFileDiff> fileDiffs
    ) {}

    /**
     * Performs a 100% read-only dry-run conversion preview across a pack directory.
     */
    public PreviewSummary previewDirectory(Path sourceDir) throws IOException {
        if (sourceDir == null || !Files.isDirectory(sourceDir)) {
            throw new IOException("Source pack directory does not exist: " + sourceDir);
        }
        int scanned = 0;
        int withChanges = 0;
        int totalLines = 0;
        int totalReviews = 0;
        List<PreviewFileDiff> diffs = new ArrayList<>();

        try (Stream<Path> stream = Files.walk(sourceDir)) {
            List<Path> files = stream
                    .filter(Files::isRegularFile)
                    .filter(p -> {
                        String n = p.getFileName().toString().toLowerCase(Locale.ROOT);
                        return n.endsWith(".yml") || n.endsWith(".yaml");
                    })
                    .sorted()
                    .toList();
            for (Path src : files) {
                scanned++;
                String rel = sourceDir.relativize(src).toString().replace('\\', '/');
                String nameLower = src.getFileName().toString().toLowerCase(Locale.ROOT);
                List<String> sample = new ArrayList<>();
                int changed = 0;
                int reviews = 0;

                if (nameLower.equals("packinfo.yml") || nameLower.equals("packinfo.yaml")) {
                    String orig = Files.readString(src, StandardCharsets.UTF_8);
                    String updated = convertPackInfoContent(orig);
                    if (!orig.equals(updated)) {
                        changed = 1;
                        sample.add("- packinfo dependency: MythicMobsPremium");
                        sample.add("+ packinfo dependency: MythicExpansion");
                    }
                } else {
                    List<String> lines = Files.readAllLines(src, StandardCharsets.UTF_8);
                    for (int i = 0; i < lines.size(); i++) {
                        String raw = lines.get(i);
                        LineConversionResult res = convertLine(raw);
                        if (res.changed()) {
                            changed++;
                            if (sample.size() < 10) {
                                sample.add("L" + (i + 1) + " - " + raw.trim());
                                sample.add("L" + (i + 1) + " + " + res.convertedLine().trim());
                            }
                        }
                        if (res.note() != null && res.note().contains("MANUAL REVIEW")) {
                            reviews++;
                        }
                    }
                }
                if (changed > 0 || reviews > 0) {
                    withChanges++;
                    diffs.add(new PreviewFileDiff(rel, changed, List.copyOf(sample), reviews));
                }
                totalLines += changed;
                totalReviews += reviews;
            }
        }
        return new PreviewSummary(scanned, withChanges, totalLines, totalReviews, List.copyOf(diffs));
    }

    /**
     * Detects top-level {@code CustomMenus:}, {@code Dialogs:}, or {@code Cinematics:} sections
     * in converted YAML content and writes them as standalone files under {@code outputDir/extracted/<kind>/}.
     */
    public static int extractInlineSections(String yamlContent, Path outputDir, String baseName) throws IOException {
        if (yamlContent == null || yamlContent.isBlank() || outputDir == null) {
            return 0;
        }
        String safeBase = (baseName == null || baseName.isBlank()) ? "pack" : baseName.replaceAll("[^a-zA-Z0-9_.-]", "_");
        String[] lines = yamlContent.split("\\R", -1);
        int extracted = 0;
        String currentKind = null;
        List<String> buffer = new ArrayList<>();

        for (String line : lines) {
            boolean topLevel = !line.isEmpty() && !Character.isWhitespace(line.charAt(0)) && !line.startsWith("#");
            if (topLevel) {
                if (currentKind != null && !buffer.isEmpty()) {
                    writeExtractedSection(outputDir, currentKind, safeBase, buffer);
                    extracted++;
                    buffer.clear();
                    currentKind = null;
                }
                String trimmed = line.trim();
                if (trimmed.equals("CustomMenus:")) {
                    currentKind = "menus";
                } else if (trimmed.equals("Dialogs:")) {
                    currentKind = "dialogs";
                } else if (trimmed.equals("Cinematics:")) {
                    currentKind = "cinematics";
                }
            } else if (currentKind != null) {
                buffer.add(line);
            }
        }
        if (currentKind != null && !buffer.isEmpty()) {
            writeExtractedSection(outputDir, currentKind, safeBase, buffer);
            extracted++;
        }
        return extracted;
    }

    private static void writeExtractedSection(Path outputDir, String kind, String baseName, List<String> lines) throws IOException {
        Path dir = outputDir.resolve("extracted").resolve(kind);
        Files.createDirectories(dir);
        List<String> normalized = new ArrayList<>(lines.size());
        for (String l : lines) {
            normalized.add(l.startsWith("  ") ? l.substring(2) : l);
        }
        Files.write(dir.resolve(baseName + ".yml"), normalized, StandardCharsets.UTF_8);
    }

    private static boolean hasPremiumProjectileArg(String lowerArgs) {
        return lowerArgs.contains("bounce=") || lowerArgs.contains("bounces=")
                || lowerArgs.contains("hitconditions=") || lowerArgs.contains("stopconditions=")
                || lowerArgs.contains("blockconditions=") || lowerArgs.contains("onbounce=");
    }

    private static boolean hasInlineMath(String text) {
        return text != null && INLINE_MATH_PATTERN.matcher(text).find();
    }
}
