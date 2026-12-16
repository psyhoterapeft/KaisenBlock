package com.cursedtech.ability;

/** Shared input-mode resolution for normal and opt-in Maximum Output casts. */
public final class MaximumOutputInputRules {
    public enum Mode { INSTANT, CHARGED, MAXIMUM_OUTPUT, UNAVAILABLE }

    private MaximumOutputInputRules() {}

    public static Mode resolve(boolean modifierDown, boolean hasMaximumOutput, boolean hasNormalCharge) {
        if (modifierDown) return hasMaximumOutput ? Mode.MAXIMUM_OUTPUT : Mode.UNAVAILABLE;
        return hasNormalCharge ? Mode.CHARGED : Mode.INSTANT;
    }

    /** Keep an already-started Maximum Output hold selected after the modifier is released. */
    public static Mode resolveSelection(boolean modifierDown, boolean hasMaximumOutput,
                                        boolean hasNormalCharge, boolean activeMaximumOutputSameSlot) {
        if (activeMaximumOutputSameSlot && hasMaximumOutput) return Mode.MAXIMUM_OUTPUT;
        return resolve(modifierDown, hasMaximumOutput, hasNormalCharge);
    }
}
