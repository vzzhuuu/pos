package com.vince.pos.shared;

public enum DocumentStatus {
    DRAFT,      // not final yet (held carts, unfinished purchases)
    POSTED,     // real and counted in stock and reports
    REVERSED    // cancelled by a reversal; stays visible in history
}