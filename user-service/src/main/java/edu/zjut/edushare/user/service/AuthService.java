package edu.zjut.edushare.user.service;

import edu.zjut.edushare.user.mapper.UserMapper;
import edu.zjut.edushare.user.dto.Forms.*;
import edu.zjut.edushare.user.model.Account;
import java.time.Instant;
import java.util.*;
import java.nio.charset.StandardCharsets;
import java.security.*;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import static org.springframework.http.HttpStatus.*;

@Service
public class AuthService {
    private final UserMapper users;
    private final BCryptPasswordEncoder encoder = new BCryptPasswordEncoder();

    public AuthService(UserMapper users) {
        this.users = users;
    }

    public String encode(String password) {
        if (password == null || password.isBlank() || password.length() < 8 ||
                password.getBytes(StandardCharsets.UTF_8).length > 72) {
            throw new ResponseStatusException(BAD_REQUEST, "密码至少 8 个字符，最多 72 字节");
        }
        return encoder.encode(password);
    }

    // 数据库只保存会话凭证的摘要。
    private String digest(String token) {
        try {
            byte[] bytes = MessageDigest.getInstance("SHA-256").digest(token.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(bytes);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    @Transactional
    public Map<String,Object> login(Login form) {
        Account user = users.byName(form.username());
        if (user == null || !user.enabled() || form.password() == null ||
                form.password().getBytes(StandardCharsets.UTF_8).length > 72 ||
                !encoder.matches(form.password(), user.passwordHash())) {
            throw new ResponseStatusException(UNAUTHORIZED, "账号或密码错误，或账号已禁用");
        }
        String token = UUID.randomUUID().toString();
        long now = Instant.now().getEpochSecond();
        users.logout(digest(token), now);
        users.saveSession(digest(token), user.id(), now + 8 * 3600);
        return Map.of("token", token, "user", user);
    }

    private String tokenHash(String header) {
        if (header == null || !header.startsWith("Bearer ")) {
            throw new ResponseStatusException(UNAUTHORIZED, "请先登录");
        }
        return digest(header.substring(7));
    }

    public Account current(String header) {
        Account user = users.session(tokenHash(header), Instant.now().getEpochSecond());
        if (user == null) throw new ResponseStatusException(UNAUTHORIZED, "登录已失效");
        return user;
    }

    public Account admin(String header) {
        Account user = current(header);
        if (!"ADMIN".equals(user.role())) throw new ResponseStatusException(FORBIDDEN, "需要平台管理员权限");
        return user;
    }

    public void logout(String header) {
        users.logout(tokenHash(header), Instant.now().getEpochSecond());
    }

    @Transactional
    public void change(String header, Password form) {
        Account user = current(header);
        if (form.oldPassword() == null || form.oldPassword().getBytes(StandardCharsets.UTF_8).length > 72 ||
                !encoder.matches(form.oldPassword(), user.passwordHash())) {
            throw new ResponseStatusException(BAD_REQUEST, "原密码错误");
        }
        if (users.password(user.id(), encode(form.newPassword()), user.passwordHash()) != 1) {
            throw new ResponseStatusException(CONFLICT, "密码已变更，请重新登录");
        }
        users.revoke(user.id());
    }
}
