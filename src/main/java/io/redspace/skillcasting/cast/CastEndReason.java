package io.redspace.skillcasting.cast;

public enum CastEndReason {
    COMPLETED,
    INTERRUPTED;

    public boolean isCompletion() {
        return this == COMPLETED;
    }
}
