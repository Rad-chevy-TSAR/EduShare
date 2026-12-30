package edu.zjut.edushare.user.model;

import com.fasterxml.jackson.annotation.JsonIgnore;

public record Account(Long id, String username, String name, String role, Long orgId,
                      boolean enabled, @JsonIgnore String passwordHash) {
    public Long getUserId() { return id; }
    public String[] getRoles() { return new String[]{role}; }
}
