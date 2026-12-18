package dev.mythicexpansion.core.registry;

/**
 * Audit status for MythicExpansion features and MythicMobs 5.14.0 parity items,
 * aligned with Section 1.2 of the Premium Parity Gap Analysis.
 */
public enum ImplementationStatus {
    /** Source code, registration, runtime handling, and automated tests all verified. */
    IMPLEMENTED,
    /** Core behavior exists, but semantics or scope are incomplete or depend on optional plugins. */
    PARTIAL,
    /** Described in specification only; no verified implementation yet. */
    DOCUMENTED_ONLY,
    /** Not yet designed or implemented. */
    MISSING,
    /** Explicitly outside MythicExpansion's extension compatibility scope. */
    NOT_APPLICABLE,
    /** Insufficient evidence from official docs/API/source to confirm parity. */
    NEEDS_VERIFICATION
}
