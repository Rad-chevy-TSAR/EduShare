package edu.zjut.edushare.usage.model;

import java.util.List;

public record Statistics(long total, long active, long currentOverdue, long historicalOverdue,
                         List<Rank> ranking) {
    public record Rank(long resourceId, String resourceName, String type, long total, long active,
                       long currentOverdue, long historicalOverdue) {}
}
