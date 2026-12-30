package edu.zjut.edushare.usage;

import edu.zjut.edushare.common.Result;
import edu.zjut.edushare.usage.client.BookingClient;
import edu.zjut.edushare.usage.mapper.UsageMapper;
import edu.zjut.edushare.usage.model.Booking;
import edu.zjut.edushare.usage.service.UsageService;
import java.time.LocalDateTime;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties={"spring.datasource.url=jdbc:h2:mem:usage;MODE=MySQL",
        "spring.cloud.nacos.discovery.enabled=false", "usage.booking-token=test"})
@AutoConfigureMockMvc
class UsageTest {
    @Autowired MockMvc mvc;
    @Autowired UsageService service;
    @Autowired UsageMapper mapper;
    @Autowired JdbcTemplate db;
    @MockBean BookingClient client;
    LocalDateTime due = LocalDateTime.of(2020,1,1,10,0);
    LocalDateTime begin = due.minusMinutes(30).plusNanos(123456000);

    Booking order(long id, String status, LocalDateTime end) {
        boolean venue = id == 2;
        return new Booking(id, venue ? 9L : 8L, venue ? "教室" : "相机", venue ? "VENUE" : "EQUIPMENT",
                3L, due, status, status.equals("APPROVED") ? null : begin, end);
    }

    @BeforeEach void clear() { db.update("DELETE FROM usage_record"); }

    @Test void equipmentStartReturnAndRetry() {
        Booking active = order(1,"IN_USE",null);
        Booking ended = order(1,"COMPLETED",due.plusSeconds(1));
        when(client.detail(1,3,"test")).thenReturn(Result.ok(order(1,"APPROVED",null)),Result.ok(active),Result.ok(ended));
        when(client.change(1,"start",3,"test")).thenReturn(Result.ok(active));
        when(client.change(1,"end",3,"test")).thenReturn(Result.ok(ended));
        assertEquals(begin,service.register(1,3L,true).actualStartTime());
        assertEquals(1,service.stats().currentOverdue());
        service.register(1,3L,false);
        service.register(1,3L,false);
        mapper.save(active);
        assertEquals(1,service.stats().historicalOverdue());
        assertEquals(0,service.stats().active());
        assertEquals(1,service.stats().total());
        verify(client,times(1)).change(1,"end",3,"test");
    }

    @Test void recoverCompletedVenueWithoutLocalStart() throws Exception {
        when(client.detail(2,3,"test")).thenReturn(Result.ok(order(2,"COMPLETED",due)));
        mvc.perform(post("/api/usages/2/end").header("X-User-Id",5).header("X-Role","APPROVER").header("X-Org-Id",3))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.type").value("VENUE"));
        verify(client,never()).change(anyLong(),anyString(),anyLong(),anyString());
        assertEquals(begin,db.queryForObject("SELECT actual_start_time FROM usage_record",LocalDateTime.class));
        assertEquals(0,service.stats().historicalOverdue());
    }

    @Test void failedWriteCanBeRepairedWithoutAnotherStart() throws Exception {
        Booking active = order(1,"IN_USE",null);
        when(client.detail(1,3,"test")).thenReturn(Result.ok(order(1,"APPROVED",null)),Result.ok(active));
        when(client.change(1,"start",3,"test")).thenReturn(Result.ok(active));
        db.execute("ALTER TABLE usage_record RENAME TO unavailable_record");
        try {
            mvc.perform(post("/api/usages/1/start").header("X-User-Id",5).header("X-Role","APPROVER").header("X-Org-Id",3))
                    .andExpect(status().isServiceUnavailable());
            mvc.perform(get("/api/usages/stats").header("X-User-Id",1).header("X-Role","ADMIN"))
                    .andExpect(status().isServiceUnavailable());
        } finally {
            db.execute("ALTER TABLE unavailable_record RENAME TO usage_record");
        }
        service.register(1,3L,true);
        verify(client,times(1)).change(1,"start",3,"test");
        assertEquals(begin,db.queryForObject("SELECT actual_start_time FROM usage_record",LocalDateTime.class));
    }

    @Test void boundaryAndRanking() throws Exception {
        mapper.save(order(2,"IN_USE",null));
        mapper.save(order(3,"COMPLETED",due));
        mapper.save(order(4,"COMPLETED",due.plusNanos(1000)));
        assertEquals(0,mapper.ranking(due).get(1).currentOverdue());
        mvc.perform(get("/api/usages/stats").header("X-User-Id",1).header("X-Role","ADMIN"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.total").value(3))
                .andExpect(jsonPath("$.data.ranking[0].total").value(2))
                .andExpect(jsonPath("$.data.historicalOverdue").value(1))
                .andExpect(jsonPath("$.data.currentOverdue").value(1));
    }

    @Test void identityAndScope() throws Exception {
        mvc.perform(get("/api/usages/stats")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/usages/stats").header("X-User-Id",3).header("X-Role","APPROVER"))
                .andExpect(status().isForbidden());
        mvc.perform(post("/api/usages/1/start").header("X-User-Id",3).header("X-Role","USER")
                .content("{\"role\":\"APPROVER\"}")).andExpect(status().isForbidden());
        verifyNoInteractions(client);
        when(client.detail(1,4,"test")).thenReturn(Result.ok(order(1,"APPROVED",null)));
        mvc.perform(post("/api/usages/1/start").header("X-User-Id",5).header("X-Role","APPROVER").header("X-Org-Id",4))
                .andExpect(status().isForbidden());
        assertEquals(0,service.stats().total());
    }

    @Test void unavailableOrWrongStatusMustNotWrite() throws Exception {
        when(client.detail(1,3,"test")).thenReturn(null,Result.ok(order(1,"APPROVED",null)));
        for (int code : new int[]{503,409}) {
            mvc.perform(post("/api/usages/1/end").header("X-User-Id",5).header("X-Role","APPROVER").header("X-Org-Id",3))
                    .andExpect(status().is(code));
        }
        assertEquals(0,service.stats().total());
    }
}
