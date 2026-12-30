package edu.zjut.edushare.booking.model;

import java.time.LocalDateTime;

public class Forms {
    public record Apply(Long resourceId, LocalDateTime startTime, LocalDateTime endTime,
                        String purpose, Integer quantity, Integer people) {}
    public record Review(Boolean approved, String reason) {}
}
