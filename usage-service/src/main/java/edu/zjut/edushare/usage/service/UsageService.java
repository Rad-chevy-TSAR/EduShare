package edu.zjut.edushare.usage.service;

import edu.zjut.edushare.common.Result;
import edu.zjut.edushare.usage.client.BookingClient;
import edu.zjut.edushare.usage.mapper.UsageMapper;
import edu.zjut.edushare.usage.model.Booking;
import edu.zjut.edushare.usage.model.Statistics;
import java.time.*;
import java.util.List;
import feign.FeignException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataAccessException;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;
import static org.springframework.http.HttpStatus.*;

@Service
public class UsageService {
    private final BookingClient client;
    private final UsageMapper mapper;
    private final String token;

    public UsageService(BookingClient client, UsageMapper mapper, @Value("${usage.booking-token}") String token) {
        this.client = client;
        this.mapper = mapper;
        this.token = token;
    }

    public Booking register(long id, Long orgId, boolean start) {
        if (id <= 0) throw new ResponseStatusException(BAD_REQUEST, "预约编号须为正整数");
        if (orgId == null || orgId <= 0) throw new ResponseStatusException(FORBIDDEN, "缺少审批单位");
        if (token.isBlank()) throw new ResponseStatusException(SERVICE_UNAVAILABLE, "尚未配置预约服务凭证");
        // 重试先取 C 的首次操作时间；只有尚未办理的订单才请求状态变更。
        Booking order = request(id, orgId, null);
        if (start && "APPROVED".equals(order.status())) {
            order = request(id, orgId, "start");
        } else if (!start && "IN_USE".equals(order.status())) {
            order = request(id, orgId, "end");
        } else if (!"COMPLETED".equals(order.status()) && !(start && "IN_USE".equals(order.status()))) {
            throw new ResponseStatusException(CONFLICT, "当前预约状态不能办理此操作");
        }
        boolean completed = "COMPLETED".equals(order.status());
        if ((!completed && !(start && "IN_USE".equals(order.status()))) || order.actualStartTime() == null
                || completed != (order.actualEndTime() != null) || order.endTime() == null
                || order.resourceId() == null || order.resourceName() == null
                || !("EQUIPMENT".equals(order.type()) || "VENUE".equals(order.type()))) {
            throw new ResponseStatusException(SERVICE_UNAVAILABLE, "预约服务返回的使用记录不完整");
        }
        try {
            mapper.save(order);
        } catch (DataAccessException e) {
            throw new ResponseStatusException(SERVICE_UNAVAILABLE, "预约已变更，请重试同步记录，勿重复发放", e);
        }
        return order;
    }

    private Booking request(long id, long orgId, String action) {
        Result<Booking> result;
        try {
            result = action == null ? client.detail(id, orgId, token) : client.change(id, action, orgId, token);
        } catch (FeignException e) {
            switch (e.status()) {
                case 400: throw new ResponseStatusException(BAD_REQUEST, "预约参数有误");
                case 403: throw new ResponseStatusException(FORBIDDEN, "无权处理此预约，请核对单位和服务授权");
                case 404: throw new ResponseStatusException(NOT_FOUND, "预约不存在");
                case 409: throw new ResponseStatusException(CONFLICT, "请核对办理时间、实际余量和预约状态");
                default: throw new ResponseStatusException(SERVICE_UNAVAILABLE, "预约服务不可用，请刷新后重试");
            }
        }
        if (result == null || result.code() != 200 || result.data() == null || !Long.valueOf(id).equals(result.data().id())) {
            throw new ResponseStatusException(SERVICE_UNAVAILABLE, "预约信息异常");
        }
        if (!Long.valueOf(orgId).equals(result.data().orgId())) {
            throw new ResponseStatusException(FORBIDDEN, "只能办理本单位资源");
        }
        return result.data();
    }

    public Statistics stats() {
        List<Statistics.Rank> rows;
        try {
            rows = mapper.ranking(LocalDateTime.now(ZoneId.of("Asia/Shanghai")));
        } catch (DataAccessException e) {
            throw new ResponseStatusException(SERVICE_UNAVAILABLE, "暂时无法查询使用统计", e);
        }
        long total = 0, active = 0, current = 0, history = 0;
        for (Statistics.Rank row : rows) {
            total += row.total();
            active += row.active();
            current += row.currentOverdue();
            history += row.historicalOverdue();
        }
        return new Statistics(total, active, current, history, rows);
    }
}
