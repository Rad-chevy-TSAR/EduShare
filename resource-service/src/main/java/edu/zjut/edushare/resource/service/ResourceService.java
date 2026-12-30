package edu.zjut.edushare.resource.service;

import edu.zjut.edushare.resource.mapper.ResourceMapper;
import edu.zjut.edushare.resource.model.Resource;
import edu.zjut.edushare.resource.model.Category;
import edu.zjut.edushare.resource.model.ResourceForm;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.transaction.annotation.Transactional;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

@Service
public class ResourceService {
    private final ResourceMapper resources;

    public ResourceService(ResourceMapper resources) {
        this.resources = resources;
    }

    public Resource detail(long id) {
        if (id <= 0) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "资源编号必须为正整数");
        }
        // 暂停后仍需保留详情，预约服务根据 enabled 判断能否新约。
        Resource resource = resources.get(id);
        if (resource == null) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "资源不存在");
        }
        return resource;
    }

    public List<Resource> list(String name, String type, Long categoryId, Long orgId) {
        if (name != null) name = name.strip();
        if (type != null && type.isBlank()) type = null;
        if (type != null && !"EQUIPMENT".equals(type) && !"VENUE".equals(type)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "资源类型无效");
        }
        if ((categoryId != null && categoryId <= 0) || (orgId != null && orgId <= 0)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "分类和单位编号必须为正整数");
        }
        return resources.search(name, type, categoryId, orgId);
    }

    // 两个写入口都在事务内先锁定资源，再校验所属单位并读取最新状态。
    private Resource lockOwnedResource(long id, long orgId) {
        if (id <= 0) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "编号必须为正整数");
        Long owner = resources.lockOwner(id);
        if (owner == null) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "资源不存在");
        if (owner != orgId) throw new ResponseStatusException(HttpStatus.FORBIDDEN, "只能维护本单位的资源");
        return detail(id);
    }

    @Transactional
    public Resource setEnabled(long id, String role, long orgId, boolean enabled) {
        requireManager(role);
        Resource current = lockOwnedResource(id, orgId);
        // 重复提交相同目标状态不反转开关。写入时再次限定单位，防止误改。
        if (current.enabled() == enabled) return current;
        if (resources.setEnabled(id, orgId, enabled) != 1) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "资源已变更，请刷新后重试");
        }
        return detail(id);
    }

    public List<Category> categories() {
        return resources.categories();
    }

    private void requireManager(String role) {
        if (!"RESOURCE".equals(role)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "仅资源管理员可以维护资源");
        }
    }

    private String checkedName(String name, int limit) {
        if (name == null || name.isBlank() || name.strip().length() > limit) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "名称不能为空且不能超过" + limit + "个字符");
        }
        return name.strip();
    }

    @Transactional
    public Category addCategory(String role, String name) {
        requireManager(role);
        try {
            resources.addCategory(checkedName(name, 64));
        } catch (DuplicateKeyException e) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "分类名称已存在，请直接选择");
        }
        return resources.category(resources.insertedId());
    }

    private ResourceForm validate(ResourceForm form) {
        String name = checkedName(form.name(), 100);
        if (form.categoryId() == null || resources.category(form.categoryId()) == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "请选择已有分类");
        }
        if ("EQUIPMENT".equals(form.type())) {
            if (form.totalStock() == null || form.totalStock() <= 0 || form.capacity() != null
                    || form.openTime() != null || form.closeTime() != null) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "设备仅填写正整数总量");
            }
        } else if ("VENUE".equals(form.type())) {
            if (form.totalStock() != null || form.capacity() == null || form.capacity() <= 0
                    || form.openTime() == null || form.closeTime() == null
                    || !form.openTime().isBefore(form.closeTime())
                    || form.openTime().getSecond() != 0 || form.closeTime().getSecond() != 0
                    || form.openTime().getNano() != 0 || form.closeTime().getNano() != 0) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "场地需填写正整数容量和当天有效的开放时段，时间精确到分钟");
            }
        } else {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "资源类型无效");
        }
        return new ResourceForm(name, form.type(), form.categoryId(), form.totalStock(),
                form.capacity(), form.openTime(), form.closeTime());
    }

    @Transactional
    public Resource save(Long id, String role, long orgId, ResourceForm form) {
        requireManager(role);
        if (id == null) {
            resources.insert(validate(form), orgId);
            return detail(resources.insertedId());
        }
        Resource current = lockOwnedResource(id, orgId);
        if (!current.type().equals(form.type())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "不能修改资源类型");
        }
        ResourceForm checked = validate(form);
        if (current.totalStock() != null && checked.totalStock() < current.totalStock()) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                    "暂时无法核对已预约和未归还数量，不能调低设备总量");
        }
        resources.update(id, orgId, checked);
        return detail(id);
    }
}
