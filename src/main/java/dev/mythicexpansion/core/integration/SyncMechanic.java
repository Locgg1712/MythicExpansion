package dev.mythicexpansion.core.integration;

import io.lumine.mythic.api.skills.ISkillMechanic;
import io.lumine.mythic.api.skills.ThreadSafetyLevel;

/** Mythic can resume a delayed skill asynchronously. Bukkit mutations require the server thread. */
public interface SyncMechanic extends ISkillMechanic {
    @Override
    default ThreadSafetyLevel getThreadSafetyLevel() {
        return ThreadSafetyLevel.SYNC_ONLY;
    }
}
