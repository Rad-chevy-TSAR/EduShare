package edu.zjut.edushare.usage.controller;

import edu.zjut.edushare.common.Result;
import org.springframework.web.bind.annotation.*;

@RestController
public class StatusController {
    @GetMapping("/api/usages/status")
    public Result<String> status() {
        return Result.ok("usage-service");
    }
}
