package edu.zjut.edushare.booking.service;

import edu.zjut.edushare.booking.client.ResourceClient.Resource;
import edu.zjut.edushare.booking.mapper.BookingMapper;
import edu.zjut.edushare.booking.model.Booking;
import edu.zjut.edushare.booking.model.Forms.*;
import java.time.LocalDateTime;
import java.util.List;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import static org.springframework.http.HttpStatus.*;

@Service
public class BookingService {
    private final BookingMapper mapper;
    private final ResourceService resources;
    private final BeijingTime clock;
    private final int graceMinutes;

    public BookingService(BookingMapper mapper, ResourceService resources, BeijingTime clock,
                          @Value("${booking.grace-minutes}") int graceMinutes) {
        this.mapper = mapper;
        this.resources = resources;
        this.clock = clock;
        this.graceMinutes = graceMinutes;
    }

    private Resource prepare(Long resourceId, LocalDateTime start, LocalDateTime end) {
        if (resourceId == null || resourceId <= 0) {
            throw new ResponseStatusException(BAD_REQUEST, "请选择资源");
        }
        BookingRules.checkTime(start, end, clock.now());
        mapper.ensureControl(resourceId);
        mapper.lockResource(resourceId);
        Resource resource = resources.detail(resourceId);
        if (!resource.enabled()) throw new ResponseStatusException(CONFLICT, "该资源已暂停预约");
        LocalDateTime now = clock.now();
        BookingRules.checkTime(start, end, now);
        mapper.expireResource(resourceId, now);
        return resource;
    }

    @Transactional
    public int available(long resourceId, LocalDateTime start, LocalDateTime end) {
        Resource resource = prepare(resourceId, start, end);
        return BookingRules.remaining(resource, start, end, mapper.overlaps(resourceId, start, end));
    }

    @Transactional
    public Booking apply(long userId, Apply form) {
        if (form.purpose() == null || form.purpose().isBlank() || form.purpose().strip().length() > 300) {
            throw new ResponseStatusException(BAD_REQUEST, "请填写 1 至 300 字的用途");
        }
        Resource resource = prepare(form.resourceId(), form.startTime(), form.endTime());
        BookingRules.checkAmount(resource, form.quantity(), form.people());
        List<Booking> orders = mapper.overlaps(resource.id(), form.startTime(), form.endTime());
        int left = BookingRules.remaining(resource, form.startTime(), form.endTime(), orders);
        if (resource.type().equals("VENUE") && left == 0) {
            throw new ResponseStatusException(CONFLICT, "场地已被预约，请更换时段");
        }
        if (form.quantity() != null && form.quantity() > left) {
            throw new ResponseStatusException(CONFLICT, "该时段设备余量为 " + left);
        }
        Booking order = new Booking();
        order.userId = userId;
        order.resourceId = resource.id();
        order.resourceName = resource.name();
        order.type = resource.type();
        order.orgId = resource.orgId();
        order.startTime = form.startTime();
        order.endTime = form.endTime();
        order.deadline = order.endTime;
        if (graceMinutes > 0 && order.startTime.plusMinutes(graceMinutes).isBefore(order.endTime)) {
            order.deadline = order.startTime.plusMinutes(graceMinutes);
        }
        order.quantity = form.quantity();
        order.people = form.people();
        order.purpose = form.purpose().strip();
        order.status = "PENDING";
        order.createdAt = clock.now();
        BookingRules.checkTime(order.startTime, order.endTime, order.createdAt);
        mapper.insert(order);
        return order;
    }

    public List<Booking> mine(long userId) {
        mapper.expireMine(userId, clock.now());
        return mapper.mine(userId);
    }

    public List<Booking> unit(long orgId) {
        mapper.expireOrg(orgId, clock.now());
        return mapper.unit(orgId);
    }

    // 先查不可变的资源编号，等锁后再读当前状态。
    private Booking locked(long id) {
        if (id <= 0) throw new ResponseStatusException(BAD_REQUEST, "预约编号无效");
        Long resourceId = mapper.resourceOf(id);
        if (resourceId == null) throw new ResponseStatusException(NOT_FOUND, "预约不存在");
        mapper.lockResource(resourceId);
        mapper.expireResource(resourceId, clock.now());
        return mapper.get(id);
    }

    private void checkUpdated(int count) {
        if (count != 1) throw new ResponseStatusException(CONFLICT, "预约状态已变化或已到期，请刷新");
    }

    @Transactional(isolation=Isolation.READ_COMMITTED, noRollbackFor=ResponseStatusException.class)
    public Booking review(long id, long reviewerId, long orgId, Review form) {
        Booking order = locked(id);
        checkOrg(order, orgId);
        if (!order.status.equals("PENDING")) throw new ResponseStatusException(CONFLICT, "只能审批待审批的预约");
        String reason = form.reason() == null ? "" : form.reason().strip();
        if (form.approved() == null || reason.length() > 300) {
            throw new ResponseStatusException(BAD_REQUEST, "请选择审批结果，意见不超过 300 字");
        }
        if (!form.approved() && reason.isBlank()) throw new ResponseStatusException(BAD_REQUEST, "拒绝时请填写原因");
        String next = form.approved() ? "APPROVED" : "REJECTED";
        LocalDateTime now = clock.now();
        checkUpdated(mapper.change(id, "PENDING", next, now));
        mapper.review(id, reviewerId, form.approved(), reason, now);
        return mapper.get(id);
    }

    @Transactional(isolation=Isolation.READ_COMMITTED, noRollbackFor=ResponseStatusException.class)
    public Booking cancel(long id, long userId) {
        Booking order = locked(id);
        if (order.userId != userId) throw new ResponseStatusException(FORBIDDEN, "只能取消本人的预约");
        if (!order.status.equals("PENDING") && !order.status.equals("APPROVED")) {
            throw new ResponseStatusException(CONFLICT, "当前状态不能取消");
        }
        checkUpdated(mapper.change(id, order.status, "CANCELLED", clock.now()));
        return mapper.get(id);
    }

    private void checkOrg(Booking order, long orgId) {
        if (order.orgId != orgId) throw new ResponseStatusException(FORBIDDEN, "只能处理本单位资源的预约");
    }

    @Transactional(isolation=Isolation.READ_COMMITTED)
    public Booking detail(long id, long orgId) {
        Booking order = locked(id);
        checkOrg(order, orgId);
        return order;
    }

    @Transactional(isolation=Isolation.READ_COMMITTED, noRollbackFor=ResponseStatusException.class)
    public Booking start(long id, long orgId) {
        Booking order = locked(id);
        checkOrg(order, orgId);
        // D 写入失败后可以按原时间补录，不能再次发放。
        if (order.actualStartTime != null) return order;
        if (!order.status.equals("APPROVED") || clock.now().isBefore(order.startTime)) {
            throw new ResponseStatusException(CONFLICT, "预约未通过或不在办理时段内");
        }
        long inUse = mapper.inUse(order.resourceId);
        if (order.type.equals("VENUE")) {
            if (inUse > 0) throw new ResponseStatusException(CONFLICT, "上一场尚未签退");
        } else {
            Resource resource = resources.detail(order.resourceId);
            if (!resource.type().equals(order.type) || !resource.orgId().equals(order.orgId)) {
                throw new ResponseStatusException(SERVICE_UNAVAILABLE, "资源信息不一致");
            }
            if (inUse + order.quantity > resource.totalStock()) {
                throw new ResponseStatusException(CONFLICT, "尚未归还的设备过多，暂时不能发放");
            }
        }
        checkUpdated(mapper.start(id, clock.now()));
        return mapper.get(id);
    }

    @Transactional(isolation=Isolation.READ_COMMITTED)
    public Booking end(long id, long orgId) {
        Booking order = locked(id);
        checkOrg(order, orgId);
        if (order.actualEndTime != null) return order;
        checkUpdated(mapper.end(id, clock.now()));
        return mapper.get(id);
    }
}
