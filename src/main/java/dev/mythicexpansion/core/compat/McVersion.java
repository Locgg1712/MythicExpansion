package dev.mythicexpansion.core.compat;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Immutable parsed Minecraft / Paper version supporting modern CalVer {@code 26.x} strings
 * (e.g. {@code 26.1.2.build.74-stable}, {@code 26.2.build.135-stable}, {@code 26.3-R0.1-SNAPSHOT},
 * {@code 26.4.1.build.90-beta}, {@code 26.5-rc-1}) as well as legacy {@code 1.21.x} strings.
 */
public record McVersion(int major, int minor, int patch, String qualifier, String raw) {

    public static final McVersion UNKNOWN = new McVersion(0, 0, 0, "", "unknown");

    private static final Pattern VERSION_PATTERN = Pattern.compile(
            "^\\s*(\\d+)\\.(\\d+)(?:\\.(\\d+))?(?:[.-](.+))?$"
    );

    public McVersion {
        qualifier = qualifier == null ? "" : qualifier.trim();
        raw = (raw == null || raw.isBlank()) ? "unknown" : raw.trim();
    }

    public static McVersion parse(String raw) {
        if (raw == null || raw.isBlank()) {
            return UNKNOWN;
        }
        String trimmed = raw.trim();
        Matcher m = VERSION_PATTERN.matcher(trimmed);
        if (!m.matches()) {
            return new McVersion(0, 0, 0, "", trimmed);
        }
        try {
            int maj = Integer.parseInt(m.group(1));
            int min = Integer.parseInt(m.group(2));
            int pat = m.group(3) != null ? Integer.parseInt(m.group(3)) : 0;
            String qual = m.group(4) != null ? m.group(4) : "";
            return new McVersion(maj, min, pat, qual, trimmed);
        } catch (NumberFormatException ignored) {
            return new McVersion(0, 0, 0, "", trimmed);
        }
    }

    public boolean isUnknown() {
        return major == 0 && minor == 0 && patch == 0;
    }

    public boolean isAtLeast(int reqMajor, int reqMinor, int reqPatch) {
        if (major != reqMajor) return major > reqMajor;
        if (minor != reqMinor) return minor > reqMinor;
        return patch >= reqPatch;
    }

    public boolean isMc121Family() {
        return major == 1 && minor == 21;
    }

    public boolean isSupported121Branch() {
        return isMc121Family() && patch >= 4;
    }

    public boolean isMc26Family() {
        return major == 26;
    }

    public boolean isMc26OrNewer() {
        return major >= 26;
    }

    public String shortLabel() {
        if (isUnknown()) {
            return "1.21.11";
        }
        if (patch == 0) {
            return major + "." + minor;
        }
        return major + "." + minor + "." + patch;
    }
}
