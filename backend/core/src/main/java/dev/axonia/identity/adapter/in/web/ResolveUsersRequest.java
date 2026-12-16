package dev.axonia.identity.adapter.in.web;

import java.util.List;

import jakarta.validation.constraints.NotNull;

/**
 * The ids to name, carried in the body rather than the query: twenty ids are already a 750-byte URL, and Tomcat refuses
 * a request line and headers that together pass 8 KB, which a large token approaches on its own.
 */
public record ResolveUsersRequest(@NotNull List<String> ids) {

    public ResolveUsersRequest {
        ids = ids == null ? null : List.copyOf(ids);
    }
}
