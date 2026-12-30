package edu.zjut.edushare.user.dto;

public class Forms {
    public record Login(String username, String password) {}
    public record Password(String oldPassword, String newPassword) {}
    public record User(String username, String name, String role, Long orgId, Boolean enabled, String password) {}
    public record Unit(String name, Long parentId) {}
}
