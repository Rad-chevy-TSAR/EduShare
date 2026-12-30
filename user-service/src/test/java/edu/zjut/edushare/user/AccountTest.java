package edu.zjut.edushare.user;

import edu.zjut.edushare.user.dto.Forms.*;
import edu.zjut.edushare.user.service.*;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.dao.DataIntegrityViolationException;
import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest(properties = {"spring.datasource.url=jdbc:h2:mem:edu;MODE=MySQL;NON_KEYWORDS=ROLE",
    "spring.cloud.nacos.discovery.enabled=false", "DEMO_PASSWORD=test-only-123"})
@Transactional
class AccountTest {
    @Autowired AuthService auth;
    @Autowired ManagementService manager;

    String login(String name) {
        return "Bearer " + auth.login(new Login(name,"test-only-123")).get("token");
    }

    @Test void roleAndLogout() {
        String token = login("teacher");
        assertEquals(403, assertThrows(ResponseStatusException.class, () -> manager.users(token)).getStatusCode().value());
        auth.logout(token);
        assertThrows(ResponseStatusException.class, () -> auth.current(token));
    }

    @Test void changeRevokesSessions() {
        String token = login("admin");
        auth.change(token, new Password("test-only-123", "changed-123"));
        assertThrows(ResponseStatusException.class, () -> auth.current(token));
        assertThrows(ResponseStatusException.class, () -> login("admin"));
        assertNotNull(auth.login(new Login("admin","changed-123")).get("token"));
    }

    @Test void disableAndSelfProtection() {
        String admin = login("admin");
        String other = login("teacher");
        var form = new User(null, "测试", "USER", auth.current(other).orgId(), false, null);
        assertThrows(ResponseStatusException.class, () -> manager.saveUser(admin,auth.current(admin).id(),form));
        manager.saveUser(admin,auth.current(other).id(),form);
        assertThrows(ResponseStatusException.class, () -> auth.current(other));
        assertThrows(ResponseStatusException.class, () -> login("teacher"));
    }

    @Test void duplicateAccount() {
        String token = login("admin");
        var form = new User("teacher","重复","USER",auth.current(token).orgId(),true,"test-only-123");
        assertThrows(DataIntegrityViolationException.class, () -> manager.saveUser(token,null,form));
    }

    @Test void orgLifecycle() {
        String token = login("admin");
        manager.saveOrg(token,null,new Unit("新学院",null));
        long id = manager.orgs(token).get(2).id();
        manager.saveOrg(token,id,new Unit("学院更名",null));
        assertEquals("学院更名",manager.orgs(token).get(2).name());
        manager.removeOrg(token,id);
        assertEquals(2,manager.orgs(token).size());
    }
}
