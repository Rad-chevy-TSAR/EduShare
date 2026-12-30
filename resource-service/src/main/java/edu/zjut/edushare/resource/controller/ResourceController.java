package edu.zjut.edushare.resource.controller;

import edu.zjut.edushare.common.Result;
import edu.zjut.edushare.resource.model.Resource;
import edu.zjut.edushare.resource.model.Category;
import edu.zjut.edushare.resource.model.ResourceForm;
import com.fasterxml.jackson.databind.JsonNode;
import edu.zjut.edushare.resource.service.ResourceService;
import java.util.List;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/resources")
public class ResourceController {
    private final ResourceService service;

    public ResourceController(ResourceService service) {
        this.service = service;
    }

    @GetMapping("/{id}")
    public Result<Resource> detail(@PathVariable long id) {
        return Result.ok(service.detail(id));
    }

    @GetMapping
    public Result<List<Resource>> list(@RequestParam(required=false) String name,
                                       @RequestParam(required=false) String type,
                                       @RequestParam(required=false) Long categoryId,
                                       @RequestParam(required=false) Long orgId) {
        return Result.ok(service.list(name, type, categoryId, orgId));
    }

    @PutMapping("/{id}/enabled")
    public Result<Resource> setEnabled(@PathVariable long id,
            @RequestHeader("X-Role") String role, @RequestHeader("X-Org-Id") long orgId,
            @RequestBody JsonNode body) {
        JsonNode enabled = body.path("enabled");
        if (!enabled.isBoolean()) {
            throw new IllegalArgumentException("enabled 必须是布尔值");
        }
        return Result.ok(service.setEnabled(id, role, orgId, enabled.booleanValue()));
    }

    @GetMapping("/categories")
    public Result<List<Category>> categories() {
        return Result.ok(service.categories());
    }

    @PostMapping("/categories")
    public Result<Category> addCategory(@RequestHeader("X-Role") String role, @RequestBody JsonNode body) {
        return Result.ok(service.addCategory(role, body.path("name").textValue()));
    }

    @PostMapping
    public Result<Resource> create(@RequestHeader("X-Role") String role, @RequestHeader("X-Org-Id") long orgId,
                                   @RequestBody ResourceForm form) {
        return Result.ok(service.save(null, role, orgId, form));
    }

    @PutMapping("/{id}")
    public Result<Resource> edit(@PathVariable long id, @RequestHeader("X-Role") String role,
                                 @RequestHeader("X-Org-Id") long orgId, @RequestBody ResourceForm form) {
        return Result.ok(service.save(id, role, orgId, form));
    }
}
