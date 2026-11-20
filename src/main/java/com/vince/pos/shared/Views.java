package com.vince.pos.shared;

// Jackson "views" decide which fields a caller may see in JSON responses.
// Fields marked @JsonView(Views.Admin.class) are hidden from everyone else.
public final class Views {
    private Views() {}

    public interface Public {}
    public interface Admin extends Public {}
}