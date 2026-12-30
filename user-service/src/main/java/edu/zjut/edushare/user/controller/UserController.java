package edu.zjut.edushare.user.controller;

import edu.zjut.edushare.common.Result;
import edu.zjut.edushare.user.service.*;
import edu.zjut.edushare.user.dto.Forms.*;
import org.springframework.web.bind.annotation.*;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;

@RestController
@RequestMapping("/api")
public class UserController {
    private final AuthService auth;
    private final ManagementService management;

    public UserController(AuthService auth, ManagementService management) {
        this.auth = auth;
        this.management = management;
    }

    @PostMapping("/auth/login")
    public Result<?> login(@RequestBody Login form) {
        return Result.ok(auth.login(form));
    }

    @PostMapping("/auth/logout")
    public Result<?> logout(@RequestHeader(value="Authorization", required=false) String header) {
        auth.logout(header);
        return Result.ok(null);
    }

    @GetMapping("/users/me")
    public Result<?> me(@RequestHeader(value="Authorization", required=false) String header) {
        return Result.ok(auth.current(header));
    }

    @PutMapping("/users/me/password")
    public Result<?> password(@RequestHeader(value="Authorization", required=false) String header,
                              @RequestBody Password form) {
        auth.change(header, form);
        return Result.ok(null);
    }

    @GetMapping("/users")
    public Result<?> users(@RequestHeader(value="Authorization", required=false) String header) {
        return Result.ok(management.users(header));
    }

    @PostMapping("/users")
    public Result<?> add(@RequestHeader(value="Authorization", required=false) String header, @RequestBody User form) {
        return Result.ok(management.saveUser(header, null, form));
    }

    @PutMapping("/users/{id}")
    public Result<?> update(@RequestHeader(value="Authorization", required=false) String header,
                            @PathVariable long id, @RequestBody User form) {
        return Result.ok(management.saveUser(header, id, form));
    }

    @GetMapping("/orgs")
    public Result<?> orgs(@RequestHeader(value="Authorization", required=false) String header) {
        return Result.ok(management.orgs(header));
    }

    @PostMapping("/orgs")
    public Result<?> addOrg(@RequestHeader(value="Authorization", required=false) String header, @RequestBody Unit form) {
        management.saveOrg(header, null, form);
        return Result.ok(null);
    }

    @PutMapping("/orgs/{id}")
    public Result<?> rename(@RequestHeader(value="Authorization", required=false) String header,
                            @PathVariable long id, @RequestBody Unit form) {
        management.saveOrg(header, id, form);
        return Result.ok(null);
    }

    @DeleteMapping("/orgs/{id}")
    public Result<?> remove(@RequestHeader(value="Authorization", required=false) String header, @PathVariable long id) {
        management.removeOrg(header, id);
        return Result.ok(null);
    }

    @ExceptionHandler(DataIntegrityViolationException.class)
    @ResponseStatus(HttpStatus.CONFLICT)
    Result<Void> conflict() {
        return new Result<>(409, "账号或组织名重复，或该组织仍有关联数据", null);
    }
}
