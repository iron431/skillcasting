package io.redspace.skillcasting.recast;

public enum RecastResult {
    TIMEOUT,
    USED_ALL_RECASTS,
    DEATH,
    INTERRUPTED;

    public boolean isInterruption() {
        return this == INTERRUPTED || this == DEATH;
    }
}
