package edu.zjut.edushare.booking.service;

import edu.zjut.edushare.booking.client.ResourceClient.Resource;
import edu.zjut.edushare.booking.model.Booking;
import java.time.LocalDateTime;
import java.util.List;
import org.springframework.web.server.ResponseStatusException;
import static org.springframework.http.HttpStatus.*;

public class BookingRules {
    public static void checkTime(LocalDateTime start, LocalDateTime end, LocalDateTime now) {
        if (start == null || end == null || !start.isAfter(now) || !end.isAfter(start) || end.getYear() > 9999) {
            throw new ResponseStatusException(BAD_REQUEST, "开始时间须晚于现在，结束时间须晚于开始时间");
        }
        if (start.getMinute() != 0 || start.getSecond() != 0 || start.getNano() != 0 ||
                end.getMinute() != 0 || end.getSecond() != 0 || end.getNano() != 0) {
            throw new ResponseStatusException(BAD_REQUEST, "请选择整点时间");
        }
    }

    public static void checkAmount(Resource resource, Integer quantity, Integer people) {
        if (resource.type().equals("EQUIPMENT")) {
            if (quantity == null || quantity <= 0 || people != null) {
                throw new ResponseStatusException(BAD_REQUEST, "设备只填写正整数数量");
            }
        } else if (people == null || people <= 0 || quantity != null || people > resource.capacity()) {
            throw new ResponseStatusException(BAD_REQUEST, "场地只填写正整数人数，且不能超过容量");
        }
    }

    public static int remaining(Resource resource, LocalDateTime start, LocalDateTime end, List<Booking> orders) {
        if (resource.type().equals("VENUE")) {
            if (!start.toLocalDate().equals(end.toLocalDate()) || start.toLocalTime().isBefore(resource.openTime())
                    || end.toLocalTime().isAfter(resource.closeTime())) {
                throw new ResponseStatusException(BAD_REQUEST, "场地须在同一天的开放时间内预约");
            }
            if (orders.isEmpty()) return 1;
            return 0;
        }

        // 每个整点的占用只有在有订单开始时才可能增加，跨天也不必遍历空闲小时。
        int peak = occupiedAt(start, orders);
        for (Booking order : orders) {
            if (order.startTime.isAfter(start)) {
                int occupied = occupiedAt(order.startTime, orders);
                if (occupied > peak) peak = occupied;
            }
        }
        return Math.max(0, resource.totalStock() - peak);
    }

    private static int occupiedAt(LocalDateTime hour, List<Booking> orders) {
        int total = 0;
        for (Booking order : orders) {
            if (!hour.isBefore(order.startTime) && hour.isBefore(order.endTime)) {
                total += order.quantity;
            }
        }
        return total;
    }
}
