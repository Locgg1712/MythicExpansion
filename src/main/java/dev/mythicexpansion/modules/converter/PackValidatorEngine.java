package dev.mythicexpansion.modules.converter;

import dev.mythicexpansion.modules.math.ExpressionEngine;
import dev.mythicexpansion.modules.targeter.ConditionExpressionParser;
import dev.mythicexpansion.modules.targeter.TargeterConditionEvaluator;
import org.yaml.snakeyaml.LoaderOptions;
import org.yaml.snakeyaml.Yaml;
import org.yaml.snakeyaml.constructor.SafeConstructor;
import org.yaml.snakeyaml.error.MarkedYAMLException;
import org.yaml.snakeyaml.error.YAMLException;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/**
 * Read-only pre-load validator for MythicExpansion / MythicMobs packs.
 * Checks YAML syntax and duplicate keys, weapon definitions &amp; cross-file IDs,
 * skill references across files, inline condition expressions, math formulas,
 * and {@code packinfo.yml} dependencies without mutating any runtime state.
 */
public final class PackValidatorEngine {

    public enum Severity {
        ERROR,
        WARNING
    }

    public record ValidationIssue(
            Path file,
            int line,
            String key,
            Severity severity,
            String message
    ) {
        public String format() {
            String location = file != null ? file.toString() : "<memory>";
            if (line > 0) {
                location += ":" + line;
            }
            String keyPart = (key != null && !key.isBlank()) ? " [" + key + "]" : "";
            return "[" + severity + "] " + location + keyPart + " — " + message;
        }
    }

    public record ValidationReport(
            List<ValidationIssue> issues,
            int filesScanned,
            Set<String> discoveredSkills,
            Set<String> discoveredWeapons
    ) {
        public boolean hasErrors() {
            return issues.stream().anyMatch(i -> i.severity() == Severity.ERROR);
        }

        public List<ValidationIssue> errors() {
            return issues.stream().filter(i -> i.severity() == Severity.ERROR).toList();
        }

        public List<ValidationIssue> warnings() {
            return issues.stream().filter(i -> i.severity() == Severity.WARNING).toList();
        }

        public String formatSummary() {
            return "Scanned " + filesScanned + " YAML file(s), "
                    + discoveredSkills.size() + " skill(s), "
                    + discoveredWeapons.size() + " weapon(s): "
                    + errors().size() + " error(s), "
                    + warnings().size() + " warning(s).";
        }
    }

    private static final Pattern CONDITION_ATTR = Pattern.compile(
            "(?i)\\b(cond|(?:hit|stop|block|terminate|self|bounce|raytrace)?conditions)\\s*=\\s*\"([^\"]*)\"");
    private static final Pattern SKILL_REF_ATTR = Pattern.compile(
            "(?i)\\b(?:mxskill|metaskill|skill)\\{[^}]*\\b(?:s|skill)\\s*=\\s*([A-Za-z0-9_.-]+)");
    private static final Pattern SKILL_CALLBACK_ATTR = Pattern.compile(
            "(?i)[{;]\\s*(?:onHitSkill|onHit|onStartSkill|onStart|onEndSkill|onEnd|onTickSkill|onTick|"
                    + "onHitBlockSkill|onBlockHitSkill|onHeadshotSkill|onTerminateSkill|onDamagedSkill|"
                    + "onAttackSkill|onShootSkill|onDeathSkill|onBounceSkill|onBounce|"
                    + "entitySkill|locationSkill|headshotSkill)\\s*=\\s*([A-Za-z_][A-Za-z0-9_.-]*)");
    private static final Pattern MATH_EXPR_ATTR = Pattern.compile(
            "(?i)\\bmxmath\\{[^}]*\\b(?:expr|expression|e)\\s*=\\s*\"([^\"]+)\"");
    private static final Pattern SOUND_ATTR = Pattern.compile(
            "(?i)\\b(?:mxSound|mxMathSound)\\{[^}]*\\b(?:sound|s)\\s*=\\s*([^;}]+)");
    private static final Pattern ORIGIN_SKILL_EXEC_ATTR = Pattern.compile(
            "(?i)\\b(?:mxSkill|mxMetaSkill|mxExec|mxRun|mxDynamic)\\{[^}]*\\b(?:origin|origintype)\\s*=\\s*([^;}]+)");
    private static final Pattern ORIGIN_MECH_ATTR = Pattern.compile(
            "(?i)\\b(?:mxOrigin|mxSetOrigin)\\{[^}]*\\b(?:type|origin)\\s*=\\s*([^;}]+)");
    private static final Pattern TOP_LEVEL_KEY_PATTERN = Pattern.compile("^([A-Za-z0-9_.-]+)\\s*:");
    private static final Pattern DUPLICATE_KEY_MSG = Pattern.compile("found duplicate key\\s+(.+)", Pattern.CASE_INSENSITIVE);
    private static final Set<String> NON_SKILL_LITERALS = Set.of("true", "false", "null", "none");

    private final ExpressionEngine expressionEngine;
    private final TargeterConditionEvaluator conditionEvaluator;

    public PackValidatorEngine() {
        this(ExpressionEngine.defaultEngine(), null);
    }

    public PackValidatorEngine(ExpressionEngine expressionEngine, TargeterConditionEvaluator conditionEvaluator) {
        this.expressionEngine = expressionEngine != null ? expressionEngine : ExpressionEngine.defaultEngine();
        this.conditionEvaluator = conditionEvaluator;
    }

    public ValidationReport validateDirectory(Path root) {
        return validateDirectory(root, Set.of());
    }

    public ValidationReport validateDirectory(Path root, Set<String> externalKnownSkills) {
        List<ValidationIssue> issues = new ArrayList<>();
        Set<String> discoveredSkills = new LinkedHashSet<>();
        Set<String> knownSkills = new LinkedHashSet<>();
        if (externalKnownSkills != null) {
            for (String s : externalKnownSkills) {
                if (s != null && !s.isBlank()) {
                    knownSkills.add(s.trim().toLowerCase(Locale.ROOT));
                }
            }
        }
        Set<String> discoveredWeapons = new LinkedHashSet<>();
        List<ParsedFile> parsedFiles = new ArrayList<>();

        if (root == null || !Files.exists(root)) {
            issues.add(new ValidationIssue(root, 0, "path", Severity.ERROR, "Directory does not exist"));
            return new ValidationReport(List.copyOf(issues), 0, Set.of(), Set.of());
        }

        List<Path> yamlFiles;
        try (Stream<Path> stream = Files.walk(root)) {
            yamlFiles = stream
                    .filter(Files::isRegularFile)
                    .filter(p -> {
                        String n = p.getFileName().toString().toLowerCase(Locale.ROOT);
                        return n.endsWith(".yml") || n.endsWith(".yaml");
                    })
                    .sorted()
                    .toList();
        } catch (IOException ex) {
            issues.add(new ValidationIssue(root, 0, "io", Severity.ERROR, "Failed reading directory: " + ex.getMessage()));
            return new ValidationReport(List.copyOf(issues), 0, Set.of(), Set.of());
        }

        // Pass 1: parse all YAML files strictly and discover skills & weapons.
        for (Path file : yamlFiles) {
            String content;
            try {
                content = Files.readString(file, StandardCharsets.UTF_8);
            } catch (IOException ex) {
                issues.add(new ValidationIssue(file, 0, "io", Severity.ERROR, "Cannot read file: " + ex.getMessage()));
                continue;
            }
            String[] lines = content.split("\\R", -1);
            Map<String, Object> rootMap = parseStrictYaml(file, content, issues);
            if (rootMap == null) {
                continue;
            }
            parsedFiles.add(new ParsedFile(file, lines, rootMap));

            String normalizedPath = root.relativize(file).toString().replace('\\', '/').toLowerCase(Locale.ROOT);
            if (isSkillFile(normalizedPath)) {
                for (String skillId : rootMap.keySet()) {
                    if (skillId != null && !skillId.isBlank()) {
                        discoveredSkills.add(skillId);
                        knownSkills.add(skillId.toLowerCase(Locale.ROOT));
                    }
                }
            } else if (!isWeaponFile(normalizedPath) && !isMenuFile(normalizedPath)
                    && !isDialogFile(normalizedPath) && !isPackInfoFile(normalizedPath)) {
                for (Map.Entry<String, Object> entry : rootMap.entrySet()) {
                    String skillId = entry.getKey();
                    if (skillId != null && !skillId.isBlank() && isInlineSkillDefinition(entry.getValue())) {
                        discoveredSkills.add(skillId);
                        knownSkills.add(skillId.toLowerCase(Locale.ROOT));
                    }
                }
            }
            if (isPackInfoFile(normalizedPath)) {
                validatePackInfo(file, lines, rootMap, issues);
            }
        }

        // Pass 2: validate weapons, cross-file skill refs, inline conditions, and math formulas.
        for (ParsedFile pf : parsedFiles) {
            String normalizedPath = root.relativize(pf.file()).toString().replace('\\', '/').toLowerCase(Locale.ROOT);
            boolean checkSkillRefs = !knownSkills.isEmpty();

            if (isWeaponFile(normalizedPath)) {
                validateWeaponFile(pf, discoveredWeapons, knownSkills, checkSkillRefs, issues);
            }
            if (isMenuFile(normalizedPath) && checkSkillRefs) {
                validateNestedSkillKey(pf, "skill", knownSkills, issues);
            }
            if (isDialogFile(normalizedPath) && checkSkillRefs) {
                validateNestedSkillKey(pf, "skill", knownSkills, issues);
            }

            validateLines(pf, knownSkills, checkSkillRefs, issues);
        }

        return new ValidationReport(
                List.copyOf(issues),
                yamlFiles.size(),
                Set.copyOf(discoveredSkills),
                Set.copyOf(discoveredWeapons)
        );
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> parseStrictYaml(Path file, String content, List<ValidationIssue> issues) {
        if (content.isBlank()) {
            return Map.of();
        }
        LoaderOptions options = new LoaderOptions();
        options.setAllowDuplicateKeys(false);
        Yaml yaml = new Yaml(new SafeConstructor(options));
        try {
            Object loaded = yaml.load(content);
            if (loaded == null) {
                return Map.of();
            }
            if (!(loaded instanceof Map<?, ?> map)) {
                issues.add(new ValidationIssue(file, 1, "<root>", Severity.ERROR, "Expected a YAML mapping at root"));
                return null;
            }
            return (Map<String, Object>) map;
        } catch (MarkedYAMLException ex) {
            int line = ex.getProblemMark() != null ? ex.getProblemMark().getLine() + 1 : 0;
            String problem = ex.getProblem() != null ? ex.getProblem() : ex.getMessage();
            String key = extractDuplicateKey(problem);
            issues.add(new ValidationIssue(file, line, key, Severity.ERROR, "YAML error: " + problem));
            return null;
        } catch (YAMLException ex) {
            issues.add(new ValidationIssue(file, 0, "<yaml>", Severity.ERROR, "YAML error: " + ex.getMessage()));
            return null;
        }
    }

    private void validatePackInfo(Path file, String[] lines, Map<String, Object> root, List<ValidationIssue> issues) {
        for (Map.Entry<String, Object> entry : root.entrySet()) {
            String key = entry.getKey();
            if ("dependencies".equalsIgnoreCase(key) || "softdependencies".equalsIgnoreCase(key)
                    || "depend".equalsIgnoreCase(key) || "softdepend".equalsIgnoreCase(key)) {
                if (entry.getValue() instanceof List<?> deps) {
                    for (Object dep : deps) {
                        if (dep != null && dep.toString().toLowerCase(Locale.ROOT).contains("mythicmobspremium")) {
                            int line = findLineContaining(lines, dep.toString(), 1);
                            issues.add(new ValidationIssue(file, line, key, Severity.WARNING,
                                    "Dependency references MythicMobsPremium; consider MythicExpansion via '/mx convert compile'"));
                        }
                    }
                }
            }
        }
    }

    @SuppressWarnings("unchecked")
    private void validateWeaponFile(
            ParsedFile pf,
            Set<String> seenWeapons,
            Set<String> knownSkills,
            boolean checkSkillRefs,
            List<ValidationIssue> issues
    ) {
        Object weaponsObj = pf.root().get("weapons");
        if (!(weaponsObj instanceof Map<?, ?> weaponsMap)) {
            issues.add(new ValidationIssue(pf.file(), 1, "weapons", Severity.ERROR, "Expected a 'weapons' section mapping"));
            return;
        }
        for (Map.Entry<?, ?> entry : weaponsMap.entrySet()) {
            String weaponId = String.valueOf(entry.getKey());
            String normalizedId = weaponId.toLowerCase(Locale.ROOT);
            int weaponLine = findKeyLine(pf.lines(), weaponId, 1);
            if (!seenWeapons.add(normalizedId)) {
                issues.add(new ValidationIssue(pf.file(), weaponLine, "weapons." + weaponId, Severity.ERROR,
                        "Duplicate weapon ID '" + weaponId + "' across pack files"));
            }
            if (!(entry.getValue() instanceof Map<?, ?> def)) {
                issues.add(new ValidationIssue(pf.file(), weaponLine, "weapons." + weaponId, Severity.ERROR,
                        "Weapon definition must be a mapping"));
                continue;
            }
            List<String> forms = new ArrayList<>();
            Object formsObj = def.get("forms");
            if (formsObj instanceof List<?> rawForms) {
                for (Object f : rawForms) {
                    if (f != null && !f.toString().isBlank()) {
                        forms.add(f.toString().trim());
                    }
                }
            }
            if (forms.isEmpty()) {
                forms.add("DEFAULT");
            }
            Set<String> lowerForms = new LinkedHashSet<>();
            for (String f : forms) {
                lowerForms.add(f.toLowerCase(Locale.ROOT));
            }
            Object defaultFormObj = def.get("defaultForm");
            if (defaultFormObj != null && !defaultFormObj.toString().isBlank()) {
                String df = defaultFormObj.toString().trim();
                if (!lowerForms.contains(df.toLowerCase(Locale.ROOT))) {
                    int line = findKeyLine(pf.lines(), "defaultForm", weaponLine);
                    issues.add(new ValidationIssue(pf.file(), line, "weapons." + weaponId + ".defaultForm",
                            Severity.ERROR, "defaultForm '" + df + "' is not listed in forms " + forms));
                }
            }
            Object triggersObj = def.get("triggers");
            if (triggersObj instanceof Map<?, ?> triggersMap) {
                for (Map.Entry<?, ?> trigEntry : triggersMap.entrySet()) {
                    String trigKey = String.valueOf(trigEntry.getKey());
                    Object trigVal = trigEntry.getValue();
                    var parsedTrig = dev.mythicexpansion.modules.weapon.WeaponTriggerType.parse(trigKey);

                    if (parsedTrig.isPresent() && trigVal instanceof Map<?, ?> trigMap) {
                        // Real WeaponRegistry schema: triggers.<TRIGGER>.skill / triggers.<TRIGGER>.forms.<FORM>(.skill)
                        Object directSkill = trigMap.get("skill");
                        if (directSkill instanceof String s && !s.isBlank() && checkSkillRefs
                                && !knownSkills.contains(s.trim().toLowerCase(Locale.ROOT))) {
                            int line = findLineContaining(pf.lines(), s.trim(), weaponLine);
                            issues.add(new ValidationIssue(pf.file(), line,
                                    "weapons." + weaponId + ".triggers." + trigKey + ".skill",
                                    Severity.ERROR, "Unknown skill reference '" + s.trim() + "'"));
                        }
                        Object nestedForms = trigMap.get("forms");
                        if (nestedForms instanceof Map<?, ?> nestedFormsMap) {
                            for (Map.Entry<?, ?> formEntry : nestedFormsMap.entrySet()) {
                                String formKey = String.valueOf(formEntry.getKey());
                                if (!lowerForms.contains(formKey.toLowerCase(Locale.ROOT))) {
                                    int line = findKeyLine(pf.lines(), formKey, weaponLine);
                                    issues.add(new ValidationIssue(pf.file(), line,
                                            "weapons." + weaponId + ".triggers." + trigKey + ".forms." + formKey,
                                            Severity.WARNING, "Trigger form '" + formKey + "' is not declared in forms " + forms));
                                }
                                String skillName = extractSkillNameFromBinding(formEntry.getValue());
                                if (checkSkillRefs && skillName != null && !knownSkills.contains(skillName.toLowerCase(Locale.ROOT))) {
                                    int line = findLineContaining(pf.lines(), skillName, weaponLine);
                                    issues.add(new ValidationIssue(pf.file(), line,
                                            "weapons." + weaponId + ".triggers." + trigKey + ".forms." + formKey,
                                            Severity.ERROR, "Unknown skill reference '" + skillName + "'"));
                                }
                            }
                        }
                    } else if (trigVal instanceof Map<?, ?> legacyActions) {
                        // Legacy form-first format: triggers.<FORM>.<TRIGGER>: <skill>
                        if (!lowerForms.contains(trigKey.toLowerCase(Locale.ROOT))) {
                            int line = findKeyLine(pf.lines(), trigKey, weaponLine);
                            issues.add(new ValidationIssue(pf.file(), line,
                                    "weapons." + weaponId + ".triggers." + trigKey,
                                    Severity.WARNING, "Trigger form '" + trigKey + "' is not declared in forms " + forms));
                        }
                        for (Map.Entry<?, ?> actionEntry : legacyActions.entrySet()) {
                            String triggerName = String.valueOf(actionEntry.getKey());
                            String skillName = extractSkillNameFromBinding(actionEntry.getValue());
                            if (checkSkillRefs && skillName != null && !knownSkills.contains(skillName.toLowerCase(Locale.ROOT))) {
                                int line = findLineContaining(pf.lines(), skillName, weaponLine);
                                issues.add(new ValidationIssue(pf.file(), line,
                                        "weapons." + weaponId + ".triggers." + trigKey + "." + triggerName,
                                        Severity.ERROR, "Unknown skill reference '" + skillName + "'"));
                            }
                        }
                    }
                }
            }
        }
    }

    private void validateNestedSkillKey(ParsedFile pf, String targetKey, Set<String> knownSkills, List<ValidationIssue> issues) {
        walkForSkillKeys(pf.file(), pf.lines(), pf.root(), "", targetKey, knownSkills, issues);
    }

    private void walkForSkillKeys(
            Path file,
            String[] lines,
            Object node,
            String keyPath,
            String targetKey,
            Set<String> knownSkills,
            List<ValidationIssue> issues
    ) {
        if (node instanceof Map<?, ?> map) {
            for (Map.Entry<?, ?> e : map.entrySet()) {
                String k = String.valueOf(e.getKey());
                String nextPath = keyPath.isEmpty() ? k : keyPath + "." + k;
                if (targetKey.equalsIgnoreCase(k) && e.getValue() instanceof String s && !s.isBlank()) {
                    String skillName = s.trim();
                    if (!skillName.contains("<") && !knownSkills.contains(skillName.toLowerCase(Locale.ROOT))) {
                        int line = findLineContaining(lines, skillName, 1);
                        issues.add(new ValidationIssue(file, line, nextPath, Severity.ERROR,
                                "Unknown skill reference '" + skillName + "'"));
                    }
                } else {
                    walkForSkillKeys(file, lines, e.getValue(), nextPath, targetKey, knownSkills, issues);
                }
            }
        } else if (node instanceof List<?> list) {
            for (int i = 0; i < list.size(); i++) {
                walkForSkillKeys(file, lines, list.get(i), keyPath + "[" + i + "]", targetKey, knownSkills, issues);
            }
        }
    }

    private void validateLines(ParsedFile pf, Set<String> knownSkills, boolean checkSkillRefs, List<ValidationIssue> issues) {
        String currentSkill = "<unknown>";
        for (int i = 0; i < pf.lines().length; i++) {
            String raw = pf.lines()[i];
            if (raw.stripLeading().startsWith("#")) {
                continue;
            }
            Matcher topKey = TOP_LEVEL_KEY_PATTERN.matcher(raw);
            if (topKey.find()) {
                currentSkill = topKey.group(1);
            }
            int lineNum = i + 1;

            Matcher condMatcher = CONDITION_ATTR.matcher(raw);
            while (condMatcher.find()) {
                String attrKey = condMatcher.group(1);
                String expr = condMatcher.group(2);
                String owner = enclosingComponentToken(raw, condMatcher.start());
                ConditionExpressionParser.ConditionNode node = ConditionExpressionParser.parse(expr);
                boolean isLocationCond = attrKey.equalsIgnoreCase("blockConditions")
                        || owner.equals("@mxlocationsinradius")
                        || owner.equals("@mxlir")
                        || ((owner.equals("mxprojectile") || owner.equals("mxbounceprojectile"))
                        && attrKey.equalsIgnoreCase("stopConditions"));
                List<String> errs;
                if (isLocationCond) {
                    errs = conditionEvaluator != null
                            ? conditionEvaluator.validateLocationCondition(node)
                            : TargeterConditionEvaluator.validateBuiltInLocationCondition(node);
                } else {
                    errs = conditionEvaluator != null
                            ? conditionEvaluator.validateCondition(node)
                            : TargeterConditionEvaluator.validateBuiltInCondition(node);
                }
                for (String err : errs) {
                    issues.add(new ValidationIssue(pf.file(), lineNum, attrKey, Severity.ERROR, err));
                }
            }

            if (checkSkillRefs) {
                Matcher skillMatcher = SKILL_REF_ATTR.matcher(raw);
                while (skillMatcher.find()) {
                    String skillName = skillMatcher.group(1);
                    if (!skillName.contains("<") && !NON_SKILL_LITERALS.contains(skillName.toLowerCase(Locale.ROOT))
                            && !knownSkills.contains(skillName.toLowerCase(Locale.ROOT))) {
                        issues.add(new ValidationIssue(pf.file(), lineNum, "skill", Severity.ERROR,
                                "Unknown skill reference '" + skillName + "'"));
                    }
                }
                Matcher cbMatcher = SKILL_CALLBACK_ATTR.matcher(raw);
                while (cbMatcher.find()) {
                    String skillName = cbMatcher.group(1);
                    if (!skillName.contains("<") && !NON_SKILL_LITERALS.contains(skillName.toLowerCase(Locale.ROOT))
                            && !knownSkills.contains(skillName.toLowerCase(Locale.ROOT))) {
                        issues.add(new ValidationIssue(pf.file(), lineNum, "callbackSkill", Severity.ERROR,
                                "Unknown skill reference '" + skillName + "'"));
                    }
                }
            }

            Matcher soundMatcher = SOUND_ATTR.matcher(raw);
            while (soundMatcher.find()) {
                String soundVal = soundMatcher.group(1).trim();
                if (soundVal.contains("<")) {
                    continue;
                }
                var spec = dev.mythicexpansion.modules.skill.MxCommonMechanics.parseSoundSpec(soundVal);
                if (!spec.valid()) {
                    issues.add(new ValidationIssue(pf.file(), lineNum, "sound", Severity.ERROR,
                            "Skill '" + currentSkill + "' has invalid sound '" + soundVal + "': " + spec.error()));
                }
            }

            validateOriginPattern(ORIGIN_SKILL_EXEC_ATTR, raw, pf.file(), lineNum, currentSkill, issues);
            validateOriginPattern(ORIGIN_MECH_ATTR, raw, pf.file(), lineNum, currentSkill, issues);

            Matcher mathMatcher = MATH_EXPR_ATTR.matcher(raw);
            while (mathMatcher.find()) {
                String expr = mathMatcher.group(1);
                if (expr.contains("<")) {
                    continue;
                }
                Map<String, String> mathErrors = expressionEngine.precompileAll(List.of(expr));
                for (Map.Entry<String, String> e : mathErrors.entrySet()) {
                    issues.add(new ValidationIssue(pf.file(), lineNum, "mxMath", Severity.ERROR,
                            "Invalid math expression '" + e.getKey() + "': " + e.getValue()));
                }
            }
        }
    }

    private static void validateOriginPattern(
            Pattern pattern,
            String rawLine,
            Path file,
            int lineNum,
            String currentSkill,
            List<ValidationIssue> issues
    ) {
        Matcher matcher = pattern.matcher(rawLine);
        while (matcher.find()) {
            String originVal = matcher.group(1).trim();
            if (originVal.contains("<")) {
                continue;
            }
            try {
                dev.mythicexpansion.core.context.OriginSpec.parse(
                        originVal, null, 0, 0, 0, 0, 0, 0, "FIRST", "FALLBACK_CURRENT", false);
            } catch (IllegalArgumentException ex) {
                issues.add(new ValidationIssue(file, lineNum, "origin", Severity.ERROR,
                        "Skill '" + currentSkill + "' has invalid origin '" + originVal + "': " + ex.getMessage()));
            }
        }
    }

    private static String extractSkillNameFromBinding(Object value) {
        if (value instanceof String s && !s.isBlank()) {
            return s.trim();
        }
        if (value instanceof Map<?, ?> map) {
            Object skillObj = map.get("skill");
            if (skillObj instanceof String s && !s.isBlank()) {
                return s.trim();
            }
        }
        return null;
    }

    private static String extractDuplicateKey(String problem) {
        if (problem == null) return "<yaml>";
        Matcher m = DUPLICATE_KEY_MSG.matcher(problem);
        return m.find() ? m.group(1).trim() : "<yaml>";
    }

    private static int findKeyLine(String[] lines, String key, int startLine) {
        String needle = key + ":";
        for (int i = Math.max(0, startLine - 1); i < lines.length; i++) {
            if (lines[i].stripLeading().startsWith(needle)) {
                return i + 1;
            }
        }
        return startLine;
    }

    private static int findLineContaining(String[] lines, String needle, int startLine) {
        if (needle == null || needle.isBlank()) return startLine;
        for (int i = Math.max(0, startLine - 1); i < lines.length; i++) {
            if (lines[i].contains(needle)) {
                return i + 1;
            }
        }
        return startLine;
    }

    static String enclosingComponentToken(String line, int attrStart) {
        if (line == null || attrStart <= 0) {
            return "";
        }
        boolean inQuotes = false;
        int braceDepth = 0;
        int openBrace = -1;
        for (int i = Math.min(attrStart - 1, line.length() - 1); i >= 0; i--) {
            char c = line.charAt(i);
            if (c == '"') {
                inQuotes = !inQuotes;
            } else if (!inQuotes) {
                if (c == '}') {
                    braceDepth++;
                } else if (c == '{') {
                    if (braceDepth == 0) {
                        openBrace = i;
                        break;
                    }
                    braceDepth--;
                }
            }
        }
        if (openBrace < 0) {
            return "";
        }
        int end = openBrace - 1;
        while (end >= 0 && (line.charAt(end) == ' ' || line.charAt(end) == '\t')) {
            end--;
        }
        int start = end;
        while (start >= 0 && isComponentTokenChar(line.charAt(start))) {
            start--;
        }
        return start < end ? line.substring(start + 1, end + 1).toLowerCase(Locale.ROOT) : "";
    }

    private static boolean isComponentTokenChar(char c) {
        return (c >= 'a' && c <= 'z')
                || (c >= 'A' && c <= 'Z')
                || (c >= '0' && c <= '9')
                || c == '_' || c == '@' || c == '.' || c == '-';
    }

    private static boolean isInlineSkillDefinition(Object value) {
        if (!(value instanceof Map<?, ?> map)) {
            return false;
        }
        Object skills = getValueIgnoreCase(map, "Skills");
        if (!(skills instanceof List<?>)) {
            return false;
        }
        return !hasKeyIgnoreCase(map, "Type")
                && !hasKeyIgnoreCase(map, "Id")
                && !hasKeyIgnoreCase(map, "Material")
                && !hasKeyIgnoreCase(map, "Drops");
    }

    private static boolean hasKeyIgnoreCase(Map<?, ?> map, String key) {
        for (Object k : map.keySet()) {
            if (k != null && key.equalsIgnoreCase(String.valueOf(k))) {
                return true;
            }
        }
        return false;
    }

    private static Object getValueIgnoreCase(Map<?, ?> map, String key) {
        for (Map.Entry<?, ?> e : map.entrySet()) {
            if (e.getKey() != null && key.equalsIgnoreCase(String.valueOf(e.getKey()))) {
                return e.getValue();
            }
        }
        return null;
    }

    private static boolean isSkillFile(String path) {
        return path.contains("/skills/") || path.startsWith("skills/");
    }

    private static boolean isWeaponFile(String path) {
        return path.contains("/weapons/") || path.startsWith("weapons/");
    }

    private static boolean isMenuFile(String path) {
        return path.contains("/menus/") || path.startsWith("menus/");
    }

    private static boolean isDialogFile(String path) {
        return path.contains("/dialogs/") || path.startsWith("dialogs/");
    }

    private static boolean isPackInfoFile(String path) {
        return path.endsWith("packinfo.yml") || path.endsWith("packinfo.yaml");
    }

    private record ParsedFile(Path file, String[] lines, Map<String, Object> root) {}
}
