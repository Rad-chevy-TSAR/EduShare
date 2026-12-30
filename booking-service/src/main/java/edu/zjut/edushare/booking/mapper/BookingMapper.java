package edu.zjut.edushare.booking.mapper;

import edu.zjut.edushare.booking.model.Booking;
import java.time.LocalDateTime;
import java.util.List;
import org.apache.ibatis.annotations.*;

@Mapper
public interface BookingMapper {
    @Insert("INSERT INTO booking_control(resource_id) VALUES(#{resourceId}) " +
            "ON DUPLICATE KEY UPDATE resource_id=#{resourceId}")
    void ensureControl(long resourceId);

    @Select("SELECT resource_id FROM booking_control WHERE resource_id=#{resourceId} FOR UPDATE")
    long lockResource(long resourceId);

    @Select("SELECT resource_id FROM booking WHERE id=#{id}")
    Long resourceOf(long id);

    String EXPIRE = "UPDATE booking SET status='EXPIRED' WHERE " +
            "((status='PENDING' AND start_time<=#{now}) OR (status='APPROVED' AND deadline<=#{now})) ";

    @Update(EXPIRE + "AND resource_id=#{resourceId}")
    void expireResource(long resourceId, LocalDateTime now);

    @Update(EXPIRE + "AND user_id=#{userId}")
    void expireMine(long userId, LocalDateTime now);

    @Update(EXPIRE + "AND org_id=#{orgId}")
    void expireOrg(long orgId, LocalDateTime now);

    // 只查与申请时间相交的有效订单，相邻时段不重叠。
    @Select("SELECT start_time,end_time,quantity FROM booking WHERE resource_id=#{resourceId} " +
            "AND status IN ('PENDING','APPROVED','IN_USE') AND start_time<#{end} AND end_time>#{start}")
    List<Booking> overlaps(long resourceId, LocalDateTime start, LocalDateTime end);

    // 逾期未归还也占用实物，场地一单算一间。
    @Select("SELECT COALESCE(SUM(COALESCE(quantity,1)),0) FROM booking " +
            "WHERE resource_id=#{resourceId} AND status='IN_USE'")
    long inUse(long resourceId);

    @Insert("INSERT INTO booking(user_id,resource_id,resource_name,type,org_id,start_time,end_time," +
            "deadline,quantity,people,purpose,status,created_at) VALUES(#{userId},#{resourceId}," +
            "#{resourceName},#{type},#{orgId},#{startTime},#{endTime},#{deadline},#{quantity}," +
            "#{people},#{purpose},#{status},#{createdAt})")
    @Options(useGeneratedKeys=true, keyProperty="id")
    void insert(Booking booking);

    String DETAIL = "SELECT b.*,r.reviewer_id,r.approved,r.reason,r.reviewed_at FROM booking b " +
            "LEFT JOIN booking_review r ON b.id=r.booking_id ";

    @Select(DETAIL + "WHERE b.id=#{id}")
    Booking get(long id);

    @Select(DETAIL + "WHERE b.user_id=#{userId} ORDER BY b.id DESC")
    List<Booking> mine(long userId);

    @Select(DETAIL + "WHERE b.org_id=#{orgId} ORDER BY b.id DESC")
    List<Booking> unit(long orgId);

    @Update("UPDATE booking SET status=#{next} WHERE id=#{id} AND status=#{previous} AND start_time>#{now}")
    int change(long id, String previous, String next, LocalDateTime now);

    @Insert("INSERT INTO booking_review(booking_id,reviewer_id,approved,reason,reviewed_at) " +
            "VALUES(#{id},#{reviewerId},#{approved},#{reason},#{now})")
    void review(long id, long reviewerId, boolean approved, String reason, LocalDateTime now);

    @Update("UPDATE booking SET status='IN_USE',actual_start_time=#{now} WHERE id=#{id} " +
            "AND status='APPROVED' AND start_time<=#{now} AND deadline>#{now}")
    int start(long id, LocalDateTime now);

    @Update("UPDATE booking SET status='COMPLETED',actual_end_time=#{now} WHERE id=#{id} AND status='IN_USE'")
    int end(long id, LocalDateTime now);
}
