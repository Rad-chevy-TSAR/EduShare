package edu.zjut.edushare.booking.controller;

import edu.zjut.edushare.common.Result;
import org.springframework.web.bind.annotation.*;

@RestController
public class StatusController {
    @GetMapping("/api/bookings/status")
    public Result<String> status() {
        return Result.ok("booking-service");
    }
}
