package dev.mythicexpansion.modules.weapon;

import java.util.UUID;

/**
 * Structured outcome and lifecycle state for a weapon skill cast attempt.
 * Distinguishes pre-accept failures (missing binding, cooldown, unavailable/rejected API, exception)
 * from accepted casts whose downstream delayed mechanics have not yet reported completion.
 */
public final class WeaponCastResult {

    private WeaponCastResult() {}

    public enum CastOutcome {
        MISSING_BINDING,
        ON_COOLDOWN,
        API_UNAVAILABLE,
        REJECTED_BY_API,
        EXCEPTION_BEFORE_ACCEPT,
        ACCEPTED
    }

    public enum CompletionState {
        NOT_STARTED,
        UNKNOWN,
        COMPLETED,
        FAILED_LATE
    }

    public record CastAttemptResult(
            String castId,
            UUID playerId,
            String weaponId,
            WeaponTriggerType trigger,
            String form,
            String skillName,
            CastOutcome outcome,
            CompletionState completionState,
            String detail,
            long timestampMillis
    ) {
        public boolean accepted() {
            return outcome == CastOutcome.ACCEPTED;
        }

        public CastAttemptResult withCompletion(CompletionState state, String newDetail) {
            return new CastAttemptResult(
                    castId, playerId, weaponId, trigger, form, skillName,
                    outcome, state, newDetail, timestampMillis
            );
        }
    }
}
