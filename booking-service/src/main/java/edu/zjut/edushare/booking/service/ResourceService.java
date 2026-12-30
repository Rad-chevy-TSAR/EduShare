package edu.zjut.edushare.booking.service;

import edu.zjut.edushare.booking.client.ResourceClient;
import edu.zjut.edushare.booking.client.ResourceClient.Resource;
import edu.zjut.edushare.common.Result;
import feign.FeignException;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;
import static org.springframework.http.HttpStatus.*;

@Service
public class ResourceService {
    private final ResourceClient client;

    public ResourceService(ResourceClient client) {
        this.client = client;
    }

    public Resource detail(long id) {
        Result<Resource> result;
        try {
            result = client.detail(id);
        } catch (FeignException.NotFound e) {
            throw new ResponseStatusException(NOT_FOUND, "资源不存在");
        } catch (FeignException e) {
            throw new ResponseStatusException(SERVICE_UNAVAILABLE, "资源服务暂不可用");
        }
        if (result == null || result.code() != 200 || result.data() == null) {
            throw new ResponseStatusException(SERVICE_UNAVAILABLE, "无法获取资源详情");
        }
        Resource r = result.data();
        boolean equipment = "EQUIPMENT".equals(r.type()) && r.totalStock() != null && r.totalStock() > 0;
        boolean venue = "VENUE".equals(r.type()) && r.capacity() != null && r.capacity() > 0
                && r.openTime() != null && r.closeTime() != null && r.openTime().isBefore(r.closeTime());
        if (r.id() == null || r.id() != id || r.orgId() == null || r.orgId() <= 0 || r.enabled() == null
                || r.name() == null || r.name().isBlank() || (!equipment && !venue)) {
            throw new ResponseStatusException(SERVICE_UNAVAILABLE, "资源信息不完整，无法核对预约");
        }
        return r;
    }
}
