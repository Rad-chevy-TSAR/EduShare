package edu.zjut.edushare.booking.controller;

import edu.zjut.edushare.booking.model.Booking;
import edu.zjut.edushare.booking.model.Forms.*;
import edu.zjut.edushare.booking.service.BookingService;
import edu.zjut.edushare.common.Result;
import java.time.LocalDateTime;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/bookings")
public class BookingController {
    private final BookingService service;

    public BookingController(BookingService service) {
        this.service = service;
    }

    private void require(String actual, String expected) {
        if (!expected.equals(actual)) throw new ResponseStatusException(HttpStatus.FORBIDDEN, "当前角色无权操作");
    }

    @GetMapping("/available")
    public Result<Integer> available(@RequestHeader("X-Role") String role,
            @RequestParam(required=false) Long resourceId, @RequestParam(required=false) LocalDateTime startTime,
            @RequestParam(required=false) LocalDateTime endTime) {
        require(role, "USER");
        if (resourceId == null) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "请选择资源");
        return Result.ok(service.available(resourceId, startTime, endTime));
    }

    @PostMapping
    public Result<Booking> apply(@RequestHeader("X-Role") String role, @RequestHeader("X-User-Id") long userId,
                                 @RequestBody Apply form) {
        require(role, "USER");
        return Result.ok(service.apply(userId, form));
    }

    @GetMapping("/mine")
    public Result<List<Booking>> mine(@RequestHeader("X-Role") String role, @RequestHeader("X-User-Id") long userId) {
        require(role, "USER");
        return Result.ok(service.mine(userId));
    }

    @PostMapping("/{id}/cancel")
    public Result<Booking> cancel(@PathVariable long id, @RequestHeader("X-Role") String role,
                                  @RequestHeader("X-User-Id") long userId) {
        require(role, "USER");
        return Result.ok(service.cancel(id, userId));
    }

    @GetMapping("/unit")
    public Result<List<Booking>> unit(@RequestHeader("X-Role") String role, @RequestHeader("X-Org-Id") long orgId) {
        require(role, "APPROVER");
        return Result.ok(service.unit(orgId));
    }

    @PostMapping("/{id}/review")
    public Result<Booking> review(@PathVariable long id, @RequestHeader("X-Role") String role,
            @RequestHeader("X-User-Id") long userId, @RequestHeader("X-Org-Id") long orgId, @RequestBody Review form) {
        require(role, "APPROVER");
        return Result.ok(service.review(id, userId, orgId, form));
    }
}
