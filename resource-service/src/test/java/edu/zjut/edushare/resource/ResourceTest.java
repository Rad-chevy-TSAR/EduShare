package edu.zjut.edushare.resource;

import org.junit.jupiter.api.Test;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.context.jdbc.Sql;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.dao.DataIntegrityViolationException;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = {"spring.datasource.url=jdbc:h2:mem:resources;MODE=MySQL",
    "spring.cloud.nacos.discovery.enabled=false"})
@AutoConfigureMockMvc
@Transactional
class ResourceTest {
    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate db;

    @Test
    @Sql({"/schema.sql", "/data.sql"})
    void restartKeepsThreeExamples() throws Exception {
        mvc.perform(get("/api/resources")).andExpect(status().isOk())
            .andExpect(jsonPath("$.data.length()").value(3))
            .andExpect(jsonPath("$.data[2].enabled").value(false));
    }

    @Test
    void equipmentAcrossUnits() throws Exception {
        mvc.perform(get("/api/resources/1").header("X-Org-Id", "1"))
            .andExpect(status().isOk()).andExpect(jsonPath("$.data.orgId").value(2))
            .andExpect(jsonPath("$.data.totalStock").value(8))
            .andExpect(jsonPath("$.data.capacity").doesNotExist())
            .andExpect(jsonPath("$.data.categoryName").value("影像设备"));
    }

    @Test
    void venue() throws Exception {
        mvc.perform(get("/api/resources/2")).andExpect(status().isOk())
            .andExpect(jsonPath("$.data.type").value("VENUE"))
            .andExpect(jsonPath("$.data.capacity").value(40))
            .andExpect(jsonPath("$.data.openTime").value("08:00:00"))
            .andExpect(jsonPath("$.data.closeTime").value("21:00:00"))
            .andExpect(jsonPath("$.data.totalStock").doesNotExist());
    }

    @Test
    void suspendedAndMissing() throws Exception {
        mvc.perform(get("/api/resources/3")).andExpect(status().isOk())
            .andExpect(jsonPath("$.data.enabled").value(false));
        mvc.perform(get("/api/resources/999")).andExpect(status().isNotFound())
            .andExpect(jsonPath("$.code").value(404));
    }

    @Test
    void invalidId() throws Exception {
        for (String id : new String[]{"0", "-1", "abc"}) {
            mvc.perform(get("/api/resources/" + id)).andExpect(status().isBadRequest());
        }
    }

    @Test
    void invalidStockAndHours() {
        assertThrows(DataIntegrityViolationException.class,
            () -> db.update("UPDATE teaching_resource SET total_stock=0 WHERE type='EQUIPMENT'"));
        assertThrows(DataIntegrityViolationException.class,
            () -> db.update("UPDATE teaching_resource SET close_time=open_time WHERE type='VENUE'"));
    }

    private void change(long id, String role, long org, String json, int code) throws Exception {
        mvc.perform(put("/api/resources/" + id + "/enabled")
                .header("X-Role", role).header("X-Org-Id", org)
                .contentType("application/json").content(json))
            .andExpect(status().is(code)).andExpect(jsonPath("$.code").value(code));
    }

    @Test
    void pauseRepeatAndRestore() throws Exception {
        for (boolean enabled : new boolean[]{false, false, true}) {
            change(1, "RESOURCE", 2, "{\"enabled\":" + enabled + "}", 200);
            mvc.perform(get("/api/resources/1")).andExpect(jsonPath("$.data.enabled").value(enabled))
                .andExpect(jsonPath("$.data.totalStock").value(8));
        }
    }

    @Test
    void forbidOtherRolesAndUnits() throws Exception {
        for (String role : new String[]{"USER", "ADMIN", "APPROVER"}) {
            change(2, role, 2, "{\"enabled\":false}", 403);
        }
        change(2, "RESOURCE", 1, "{\"enabled\":false,\"orgId\":2}", 403);
        mvc.perform(get("/api/resources/2")).andExpect(jsonPath("$.data.enabled").value(true));
    }

    @Test
    void rejectInvalidChange() throws Exception {
        for (String body : new String[]{"{}", "{\"enabled\":null}", "{\"enabled\":1}", "{\"enabled\":\"false\"}"}) {
            change(3, "RESOURCE", 2, body, 400);
        }
        change(0, "RESOURCE", 2, "{\"enabled\":true}", 400);
        change(999, "RESOURCE", 2, "{\"enabled\":true}", 404);
        mvc.perform(get("/api/resources/3")).andExpect(jsonPath("$.data.enabled").value(false));
    }

    private static final String CAMERA = """
        {"name":" 相机 ","type":"EQUIPMENT","categoryId":1,"totalStock":10,"orgId":9,"enabled":true}
        """;
    private static final String ROOM = """
        {"name":"教室","type":"VENUE","categoryId":2,"capacity":20,"openTime":"09:00","closeTime":"18:00"}
        """;

    private org.springframework.test.web.servlet.ResultActions save(Long id, String body) throws Exception {
        var request = id == null ? post("/api/resources") : put("/api/resources/" + id);
        return mvc.perform(request.header("X-Role","RESOURCE").header("X-Org-Id",2)
                .contentType("application/json").content(body));
    }

    @Test
    void manageCategories() throws Exception {
        String json = "{\"name\":\" 音响设备 \"}";
        mvc.perform(post("/api/resources/categories").header("X-Role","RESOURCE")
            .contentType("application/json").content(json)).andExpect(status().isOk())
            .andExpect(jsonPath("$.data.name").value("音响设备"));
        mvc.perform(get("/api/resources/categories")).andExpect(jsonPath("$.data.length()").value(3));
        mvc.perform(post("/api/resources/categories").header("X-Role","RESOURCE")
            .contentType("application/json").content(json)).andExpect(status().isConflict());
        mvc.perform(post("/api/resources/categories").header("X-Role","USER")
            .contentType("application/json").content(json)).andExpect(status().isForbidden());
    }

    @Test
    void newResourcesArePausedAndOwnedByManagerUnit() throws Exception {
        save(null, CAMERA).andExpect(status().isOk()).andExpect(jsonPath("$.data.enabled").value(false))
            .andExpect(jsonPath("$.data.name").value("相机")).andExpect(jsonPath("$.data.orgId").value(2));
        save(null, ROOM).andExpect(status().isOk()).andExpect(jsonPath("$.data.capacity").value(20));
    }

    @Test
    void editBothTypes() throws Exception {
        save(1L, CAMERA).andExpect(status().isOk()).andExpect(jsonPath("$.data.totalStock").value(10))
            .andExpect(jsonPath("$.data.enabled").value(true));
        save(1L, CAMERA.replace(":10",":9")).andExpect(status().isServiceUnavailable());
        mvc.perform(get("/api/resources/1")).andExpect(jsonPath("$.data.totalStock").value(10));
        save(2L, ROOM).andExpect(status().isOk()).andExpect(jsonPath("$.data.openTime").value("09:00:00"));
        save(2L, CAMERA).andExpect(status().isBadRequest());
        save(999L, CAMERA).andExpect(status().isNotFound());
    }

    @Test
    void rejectInvalidForms() throws Exception {
        for (String json : new String[]{CAMERA.replace(":10",":1.5"), CAMERA.replace(":10",":0"),
                CAMERA.replace("相机",""), CAMERA.replace("categoryId\":1","categoryId\":999"),
                ROOM.replace("18:00","08:00"), ROOM.replace(":20",":0"),
                ROOM.replace("capacity","totalStock")}) {
            save(null, json).andExpect(status().isBadRequest());
        }
    }

    @Test
    void rejectForeignEditAndUserCreate() throws Exception {
        mvc.perform(put("/api/resources/1").header("X-Role","RESOURCE").header("X-Org-Id",1)
            .contentType("application/json").content(CAMERA)).andExpect(status().isForbidden());
        mvc.perform(post("/api/resources").header("X-Role","USER").header("X-Org-Id",2)
            .contentType("application/json").content(CAMERA)).andExpect(status().isForbidden());
        mvc.perform(get("/api/resources/1")).andExpect(jsonPath("$.data.totalStock").value(8));
    }

    @Test
    void searchByNameAndAllFilters() throws Exception {
        mvc.perform(get("/api/resources").param("name","  a10 ").param("type","VENUE")
                .param("categoryId","2").param("orgId","2"))
            .andExpect(status().isOk()).andExpect(jsonPath("$.data.length()").value(1))
            .andExpect(jsonPath("$.data[0].id").value(2));
        mvc.perform(get("/api/resources").param("name","机").param("type","VENUE"))
            .andExpect(status().isOk()).andExpect(jsonPath("$.data.length()").value(0));
    }

    @Test
    void filterIndependentlyAndIncludePaused() throws Exception {
        db.update("UPDATE teaching_resource SET org_id=1 WHERE id=3");
        mvc.perform(get("/api/resources").param("orgId","1"))
            .andExpect(jsonPath("$.data.length()").value(1))
            .andExpect(jsonPath("$.data[0].enabled").value(false));
        mvc.perform(get("/api/resources").param("categoryId","1").param("orgId","2"))
            .andExpect(jsonPath("$.data.length()").value(1))
            .andExpect(jsonPath("$.data[0].id").value(1));
        mvc.perform(get("/api/resources").param("type","EQUIPMENT"))
            .andExpect(jsonPath("$.data.length()").value(2));
    }

    @Test
    void searchLiteralAndBlank() throws Exception {
        db.update("UPDATE teaching_resource SET name='100%_相机' WHERE id=1");
        mvc.perform(get("/api/resources").param("name","%_"))
            .andExpect(jsonPath("$.data.length()").value(1));
        mvc.perform(get("/api/resources").param("name","  ").param("type",""))
            .andExpect(jsonPath("$.data.length()").value(3));
    }

    @Test
    void invalidFilter() throws Exception {
        for (String query : new String[]{"type=OTHER", "categoryId=0", "orgId=-1", "orgId=abc"}) {
            mvc.perform(get("/api/resources?" + query)).andExpect(status().isBadRequest());
        }
    }

    @Test
    void editingPausedResourcePreservesOwnerAndStatus() throws Exception {
        save(3L, CAMERA).andExpect(status().isOk())
            .andExpect(jsonPath("$.data.orgId").value(2))
            .andExpect(jsonPath("$.data.enabled").value(false))
            .andExpect(jsonPath("$.data.totalStock").value(10));
        change(3, "RESOURCE", 2, "{\"enabled\":true}", 200);
        mvc.perform(get("/api/resources/3")).andExpect(jsonPath("$.data.totalStock").value(10))
            .andExpect(jsonPath("$.data.enabled").value(true));
    }

    @Test
    void failedReductionDoesNotChangeOtherFields() throws Exception {
        save(1L, CAMERA.replace(":10",":7")).andExpect(status().isServiceUnavailable());
        mvc.perform(get("/api/resources/1")).andExpect(jsonPath("$.data.name").value("微单相机"))
            .andExpect(jsonPath("$.data.totalStock").value(8))
            .andExpect(jsonPath("$.data.enabled").value(true));
    }

    @Test
    void validateNamesAndTimePrecision() throws Exception {
        for (String name : new String[]{"   ", "长".repeat(65)}) {
            mvc.perform(post("/api/resources/categories").header("X-Role","RESOURCE")
                .contentType("application/json").content("{\"name\":\"" + name + "\"}"))
                .andExpect(status().isBadRequest());
        }
        save(null, CAMERA.replace("相机", "机".repeat(101))).andExpect(status().isBadRequest());
        save(null, ROOM.replace("09:00", "09:00:01")).andExpect(status().isBadRequest());
        mvc.perform(get("/api/resources/categories")).andExpect(jsonPath("$.data.length()").value(2));
    }
}
