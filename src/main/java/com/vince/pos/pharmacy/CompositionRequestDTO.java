package com.vince.pos.pharmacy;

// On an update, a field that is not sent stays as it is
public record CompositionRequestDTO(String name, Boolean active) {
}