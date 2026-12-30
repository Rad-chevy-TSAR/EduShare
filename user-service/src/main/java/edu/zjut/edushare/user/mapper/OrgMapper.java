package edu.zjut.edushare.user.mapper;

import java.util.List;
import org.apache.ibatis.annotations.*;
import edu.zjut.edushare.user.model.Org;

@Mapper
public interface OrgMapper {
    @Select("SELECT id,name,parent_id FROM organization ORDER BY id")
    List<Org> all();

    @Select("SELECT id,name,parent_id FROM organization WHERE id=#{id}")
    Org get(long id);

    @Insert("INSERT INTO organization(name,parent_id) VALUES(#{name},#{parentId})")
    void add(Org org);

    @Update("UPDATE organization SET name=#{name} WHERE id=#{id}")
    void rename(Org org);

    @Delete("DELETE FROM organization WHERE id=#{id}")
    int delete(long id);
}
