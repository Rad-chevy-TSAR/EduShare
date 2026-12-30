package edu.zjut.edushare.usage.client;

import edu.zjut.edushare.common.Result;
import edu.zjut.edushare.usage.model.Booking;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.*;

@FeignClient(name="booking-service", path="/internal/bookings")
public interface BookingClient {
    @GetMapping("/{id}")
    Result<Booking> detail(@PathVariable("id") long id, @RequestHeader("X-Org-Id") long orgId,
                           @RequestHeader("X-Usage-Token") String token);

    @PostMapping("/{id}/{action}")
    Result<Booking> change(@PathVariable("id") long id, @PathVariable("action") String action,
                           @RequestHeader("X-Org-Id") long orgId, @RequestHeader("X-Usage-Token") String token);
}
