package edu.zjut.edushare.booking.client;

import edu.zjut.edushare.common.Result;
import java.time.LocalTime;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.*;

@FeignClient("resource-service")
public interface ResourceClient {
    record Resource(Long id, String name, String type, Long orgId, Boolean enabled,
                    Integer totalStock, Integer capacity, LocalTime openTime, LocalTime closeTime) {}

    @GetMapping("/api/resources/{id}")
    Result<Resource> detail(@PathVariable("id") long id);
}
