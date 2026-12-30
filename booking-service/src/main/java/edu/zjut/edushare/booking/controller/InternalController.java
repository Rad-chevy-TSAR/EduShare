package edu.zjut.edushare.booking.controller;

import edu.zjut.edushare.booking.model.Booking;
import edu.zjut.edushare.booking.service.BookingService;
import edu.zjut.edushare.common.Result;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/internal/bookings")
public class InternalController {
    private final BookingService service;
    private final String usageToken;

    public InternalController(BookingService service, @Value("${booking.usage-token}") String usageToken) {
        this.service = service;
        this.usageToken = usageToken;
    }

    // 只有 D 可以传递已验证的审批员单位。未配置凭证时关闭内部接口。
    private void authorize(String token, Long orgId) {
        if (usageToken.isBlank() || !usageToken.equals(token) || orgId == null || orgId <= 0) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "使用服务未授权或缺少审批单位");
        }
    }

    @GetMapping("/{id}")
    public Result<Booking> detail(@PathVariable long id, @RequestHeader(value="X-Usage-Token", required=false) String token,
                                  @RequestHeader(value="X-Org-Id", required=false) Long orgId) {
        authorize(token, orgId);
        return Result.ok(service.detail(id, orgId));
    }

    @PostMapping("/{id}/start")
    public Result<Booking> start(@PathVariable long id, @RequestHeader(value="X-Usage-Token", required=false) String token,
                                 @RequestHeader(value="X-Org-Id", required=false) Long orgId) {
        authorize(token, orgId);
        return Result.ok(service.start(id, orgId));
    }

    @PostMapping("/{id}/end")
    public Result<Booking> end(@PathVariable long id, @RequestHeader(value="X-Usage-Token", required=false) String token,
                               @RequestHeader(value="X-Org-Id", required=false) Long orgId) {
        authorize(token, orgId);
        return Result.ok(service.end(id, orgId));
    }
}
