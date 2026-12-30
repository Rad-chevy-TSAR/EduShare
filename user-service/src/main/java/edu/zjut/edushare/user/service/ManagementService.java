package edu.zjut.edushare.user.service;

import edu.zjut.edushare.user.mapper.*;
import edu.zjut.edushare.user.model.*;
import edu.zjut.edushare.user.dto.Forms.*;
import java.util.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import static org.springframework.http.HttpStatus.*;

@Service
public class ManagementService {
    private final AuthService auth;
    private final UserMapper users;
    private final OrgMapper orgs;

    public ManagementService(AuthService auth, UserMapper users, OrgMapper orgs) {
        this.auth = auth;
        this.users = users;
        this.orgs = orgs;
    }

    public List<Account> users(String header) {
        auth.admin(header);
        return users.all();
    }

    private String name(String value) {
        if (value == null || value.isBlank() || value.strip().length() > 50)
            throw new ResponseStatusException(BAD_REQUEST, "名称长度应为 1 至 50 个字符");
        return value.strip();
    }

    @Transactional
    public Account saveUser(String header, Long id, User form) {
        Account actor = auth.admin(header);
        if (form.role() == null || !Set.of("USER","RESOURCE","APPROVER","ADMIN").contains(form.role())
                || form.orgId() == null || orgs.get(form.orgId()) == null || form.enabled() == null)
            throw new ResponseStatusException(BAD_REQUEST, "请检查角色、单位和启用状态");
        if (id == null) {
            if (form.username() == null || !form.username().matches("[A-Za-z0-9_.-]{3,32}"))
                throw new ResponseStatusException(BAD_REQUEST, "账号需为 3 至 32 位字母、数字、点、横线或下划线");
            users.add(new Account(null, form.username(), name(form.name()), form.role(), form.orgId(),
                    form.enabled(), auth.encode(form.password())));
            return users.byName(form.username());
        }
        Account old = users.byId(id);
        if (old == null) throw new ResponseStatusException(NOT_FOUND, "用户不存在");
        if (actor.id().equals(id) && (!form.enabled() || !"ADMIN".equals(form.role())))
            throw new ResponseStatusException(CONFLICT, "不能禁用自己或移除自己的管理权限");
        users.update(new Account(id, old.username(), name(form.name()), form.role(), form.orgId(), form.enabled(), null));
        if (!form.enabled() || !old.role().equals(form.role()) || !old.orgId().equals(form.orgId()))
            users.revoke(id);
        return users.byId(id);
    }

    public List<Org> orgs(String header) {
        auth.current(header);
        return orgs.all();
    }

    @Transactional
    public void saveOrg(String header, Long id, Unit form) {
        auth.admin(header);
        if (id == null) {
            if (form.parentId() != null) {
                Org parent = orgs.get(form.parentId());
                if (parent == null || parent.parentId() != null)
                    throw new ResponseStatusException(BAD_REQUEST, "上级必须是学院");
            }
            orgs.add(new Org(null, name(form.name()), form.parentId()));
        } else {
            if (orgs.get(id) == null) throw new ResponseStatusException(NOT_FOUND, "组织不存在");
            orgs.rename(new Org(id, name(form.name()), null));
        }
    }

    public void removeOrg(String header, long id) {
        auth.admin(header);
        if (orgs.delete(id) == 0) throw new ResponseStatusException(NOT_FOUND, "组织不存在");
    }
}
