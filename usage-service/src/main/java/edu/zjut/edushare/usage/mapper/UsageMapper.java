package edu.zjut.edushare.usage.mapper;

import edu.zjut.edushare.usage.model.Booking;
import edu.zjut.edushare.usage.model.Statistics.Rank;
import java.time.LocalDateTime;
import java.util.List;
import org.apache.ibatis.annotations.*;

@Mapper
public interface UsageMapper {
    // 同一预约只保存一次；乱序到达的开始请求不能清空实际结束时间。
    @Insert("""
        INSERT INTO usage_record (booking_id, resource_id, resource_name, type, org_id,
                                  end_time, actual_start_time, actual_end_time)
        VALUES (#{id}, #{resourceId}, #{resourceName}, #{type}, #{orgId},
                #{endTime}, #{actualStartTime}, #{actualEndTime})
        ON DUPLICATE KEY UPDATE actual_end_time = COALESCE(actual_end_time, #{actualEndTime})
        """)
    void save(Booking booking);

    // 一行即一笔已开始的预约；资源改名后仍按 ID 合并，用预约编号最大一笔的名称展示。
    @Select("""
        SELECT r.resource_id, r.resource_name, r.type, t.total, t.active, t.current_overdue, t.historical_overdue
        FROM (
            SELECT resource_id, MAX(booking_id) AS sample_id, COUNT(*) AS total,
                   SUM(CASE WHEN actual_end_time IS NULL THEN 1 ELSE 0 END) AS active,
                   SUM(CASE WHEN actual_end_time IS NULL AND #{now} > end_time THEN 1 ELSE 0 END) AS current_overdue,
                   SUM(CASE WHEN actual_end_time > end_time THEN 1 ELSE 0 END) AS historical_overdue
            FROM usage_record GROUP BY resource_id
        ) t JOIN usage_record r ON r.booking_id = t.sample_id
        ORDER BY t.total DESC, r.resource_id
        """)
    List<Rank> ranking(LocalDateTime now);
}
