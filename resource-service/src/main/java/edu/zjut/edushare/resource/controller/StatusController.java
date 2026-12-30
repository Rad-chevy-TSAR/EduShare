package edu.zjut.edushare.resource.controller;

import edu.zjut.edushare.common.Result;
import org.springframework.web.bind.annotation.*;

@RestController
public class StatusController {
    @GetMapping("/api/resources/status")
    public Result<String> status() {
        return Result.ok("resource-service");
    }
}
