package com.vince.pos.inventory;

public enum AdjustmentReason {
    DAMAGED, EXPIRED, LOST, FOUND, COUNT_CORRECTION, OTHER;

    // Write-offs can only take stock away; FOUND can only add it; the rest go either way
    public boolean onlyRemoves() {
        return this == DAMAGED || this == EXPIRED || this == LOST;
    }

    public boolean onlyAdds() {
        return this == FOUND;
    }
}