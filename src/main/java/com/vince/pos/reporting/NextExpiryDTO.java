package com.vince.pos.reporting;

import java.time.LocalDateTime;

// Only a date, never a cost: the sale screen is open to cashiers
public record NextExpiryDTO(LocalDateTime expiryDate) {}