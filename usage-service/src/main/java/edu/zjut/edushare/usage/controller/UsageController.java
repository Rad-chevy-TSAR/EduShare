package edu.zjut.edushare.usage.controller;

import edu.zjut.edushare.common.Result;
import edu.zjut.edushare.usage.model.Booking;
import edu.zjut.edushare.usage.model.Statistics;
import edu.zjut.edushare.usage.service.UsageService;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import static org.springframework.http.HttpStatus.*;

@RestController
@RequestMapping("/api/usages")
public class UsageController {
    private final UsageService service;

    public UsageController(UsageService service) {
        this.service = service;
    }

    private void require(Long userId, String role, String expected) {
        if (userId == null || userId <= 0) throw new ResponseStatusException(UNAUTHORIZED, "请先登录");
        if (!expected.equals(role)) throw new ResponseStatusException(FORBIDDEN, "无权执行该操作");
    }

    @PostMapping("/{bookingId}/{action:start|end}")
    public Result<Booking> register(@PathVariable long bookingId, @PathVariable String action,
            @RequestHeader(value="X-User-Id", required=false) Long userId,
            @RequestHeader(value="X-Org-Id", required=false) Long orgId,
            @RequestHeader(value="X-Role", required=false) String role) {
        require(userId, role, "APPROVER");
        return Result.ok(service.register(bookingId, orgId, action.equals("start")));
    }

    @GetMapping("/stats")
    public Result<Statistics> stats(@RequestHeader(value="X-User-Id", required=false) Long userId,
            @RequestHeader(value="X-Role", required=false) String role) {
        require(userId, role, "ADMIN");
        return Result.ok(service.stats());
    }
}
