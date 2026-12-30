package edu.zjut.edushare.user.config;

import edu.zjut.edushare.user.mapper.*;
import edu.zjut.edushare.user.model.*;
import edu.zjut.edushare.user.service.AuthService;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.CommandLineRunner;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
public class DemoData implements CommandLineRunner {
    private final UserMapper users;
    private final OrgMapper orgs;
    private final AuthService auth;
    private final String password;

    public DemoData(UserMapper users, OrgMapper orgs, AuthService auth,
                    @Value("${DEMO_PASSWORD:EduShare2026!}") String password) {
        this.users = users;
        this.orgs = orgs;
        this.auth = auth;
        this.password = password;
    }

    @Override
    @Transactional
    public void run(String... args) {
        if (!users.all().isEmpty()) return;
        orgs.add(new Org(null, "教育学院", null));
        long college = orgs.all().get(0).id();
        orgs.add(new Org(null, "教育技术实验中心", college));
        long unit = orgs.all().get(1).id();
        create("admin", "平台管理员", "ADMIN", college);
        create("teacher", "普通师生", "USER", college);
        create("resource", "资源管理员", "RESOURCE", unit);
        create("approver", "预约审批员", "APPROVER", unit);
    }

    private void create(String username, String name, String role, long orgId) {
        users.add(new Account(null, username, name, role, orgId, true, auth.encode(password)));
    }
}
