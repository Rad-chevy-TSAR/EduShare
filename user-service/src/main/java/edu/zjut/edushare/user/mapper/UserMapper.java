package edu.zjut.edushare.user.mapper;

import java.util.List;
import org.apache.ibatis.annotations.*;
import edu.zjut.edushare.user.model.*;

@Mapper
public interface UserMapper {
    String FIELDS = "SELECT id,username,name,role,org_id,enabled,password_hash FROM edu_user ";

    @Select(FIELDS + "WHERE username=#{username}")
    Account byName(String username);

    @Select(FIELDS + "WHERE id=#{id}")
    Account byId(long id);

    @Select(FIELDS + "ORDER BY id")
    List<Account> all();

    @Insert("INSERT INTO edu_user(username,name,role,org_id,enabled,password_hash) " +
            "VALUES(#{username},#{name},#{role},#{orgId},#{enabled},#{passwordHash})")
    void add(Account user);

    @Update("UPDATE edu_user SET name=#{name},role=#{role},org_id=#{orgId},enabled=#{enabled} WHERE id=#{id}")
    int update(Account user);

    @Update("UPDATE edu_user SET password_hash=#{hash} WHERE id=#{id} AND password_hash=#{oldHash}")
    int password(long id, String hash, String oldHash);

    @Insert("INSERT INTO login_session(token_hash,user_id,expires_at) VALUES(#{hash},#{id},#{expires})")
    void saveSession(String hash, long id, long expires);

    @Select(FIELDS + "WHERE enabled=TRUE AND id=(SELECT user_id FROM login_session " +
            "WHERE token_hash=#{hash} AND expires_at>#{now})")
    Account session(String hash, long now);

    @Delete("DELETE FROM login_session WHERE token_hash=#{hash} OR expires_at<=#{now}")
    void logout(String hash, long now);

    @Delete("DELETE FROM login_session WHERE user_id=#{id}")
    void revoke(long id);
}
