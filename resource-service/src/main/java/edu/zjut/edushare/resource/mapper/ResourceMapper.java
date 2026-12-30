package edu.zjut.edushare.resource.mapper;

import edu.zjut.edushare.resource.model.Resource;
import edu.zjut.edushare.resource.model.Category;
import edu.zjut.edushare.resource.model.ResourceForm;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Update;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Select;
import java.util.List;

@Mapper
public interface ResourceMapper {
    String QUERY = """
        SELECT r.id, r.name, r.type, r.org_id, r.enabled, r.total_stock, r.capacity,
               r.open_time, r.close_time, r.category_id, c.name AS category_name
        FROM teaching_resource r JOIN resource_category c ON r.category_id = c.id
        """;

    @Select(QUERY + " WHERE r.id = #{id}")
    Resource get(long id);

    // 仅拼接已选条件，LOCATE 按字面匹配名称中的百分号和下划线。
    @Select("<script>" + QUERY + """
        <where>
            <if test="name != null and name.length() > 0">
                AND LOCATE(LOWER(#{name}), LOWER(r.name)) > 0
            </if>
            <if test="type != null">AND r.type = #{type}</if>
            <if test="categoryId != null">AND r.category_id = #{categoryId}</if>
            <if test="orgId != null">AND r.org_id = #{orgId}</if>
        </where>
        ORDER BY r.enabled DESC, r.id
        </script>
        """)
    List<Resource> search(@Param("name") String name, @Param("type") String type,
                          @Param("categoryId") Long categoryId, @Param("orgId") Long orgId);

    @Update("UPDATE teaching_resource SET enabled=#{enabled} WHERE id=#{id} AND org_id=#{orgId}")
    int setEnabled(@Param("id") long id, @Param("orgId") long orgId, @Param("enabled") boolean enabled);

    @Select("SELECT id, name FROM resource_category ORDER BY id")
    List<Category> categories();

    @Select("SELECT id, name FROM resource_category WHERE id=#{id}")
    Category category(long id);

    @Insert("INSERT INTO resource_category(name) VALUES(#{name})")
    void addCategory(String name);

    @Insert("""
        INSERT INTO teaching_resource(name, type, category_id, org_id, enabled, total_stock, capacity, open_time, close_time)
        VALUES(#{f.name}, #{f.type}, #{f.categoryId}, #{orgId}, FALSE, #{f.totalStock}, #{f.capacity}, #{f.openTime}, #{f.closeTime})
        """)
    void insert(@Param("f") ResourceForm form, @Param("orgId") long orgId);

    // 在同一事务的连接上获取本次新增的自增编号。
    @Select("SELECT LAST_INSERT_ID()")
    long insertedId();

    @Select("SELECT org_id FROM teaching_resource WHERE id=#{id} FOR UPDATE")
    Long lockOwner(long id);

    @Update("""
        UPDATE teaching_resource SET name=#{f.name}, category_id=#{f.categoryId},
            total_stock=#{f.totalStock}, capacity=#{f.capacity}, open_time=#{f.openTime}, close_time=#{f.closeTime}
        WHERE id=#{id} AND org_id=#{orgId}
        """)
    int update(@Param("id") long id, @Param("orgId") long orgId, @Param("f") ResourceForm form);
}
