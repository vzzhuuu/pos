package com.vince.pos.reporting;

import com.vince.pos.settings.RopMethod;

// The reorder point for tab 1 of the product form, in base units.
// With MANUAL the screen shows an input (the typed number); with MOVING_AVERAGE it is read-only.
public record RopDTO(Long productId, RopMethod method, int rop) {
}