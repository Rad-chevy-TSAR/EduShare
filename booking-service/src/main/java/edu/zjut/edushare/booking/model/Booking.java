package edu.zjut.edushare.booking.model;

import java.time.LocalDateTime;

public class Booking {
    public Long id;
    public Long userId;
    public Long resourceId;
    public String resourceName;
    public String type;
    public Long orgId;
    public LocalDateTime startTime;
    public LocalDateTime endTime;
    public LocalDateTime deadline;
    public Integer quantity;
    public Integer people;
    public String purpose;
    public String status;
    public LocalDateTime createdAt;
    public LocalDateTime actualStartTime;
    public LocalDateTime actualEndTime;
    public Long reviewerId;
    public Boolean approved;
    public String reason;
    public LocalDateTime reviewedAt;
}
