package edu.zjut.edushare.usage.model;

import java.time.LocalDateTime;

public record Booking(Long id, Long resourceId, String resourceName, String type, Long orgId,
                      LocalDateTime endTime, String status, LocalDateTime actualStartTime,
                      LocalDateTime actualEndTime) {}
