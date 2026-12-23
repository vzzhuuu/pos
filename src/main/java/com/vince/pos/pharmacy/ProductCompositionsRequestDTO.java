package com.vince.pos.pharmacy;

import java.util.List;

// The whole list the product should have afterwards. An empty list clears it.
public record ProductCompositionsRequestDTO(List<Long> compositionIds) {
}