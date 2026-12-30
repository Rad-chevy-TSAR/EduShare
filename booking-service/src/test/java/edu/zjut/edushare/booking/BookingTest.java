package edu.zjut.edushare.booking;

import edu.zjut.edushare.booking.client.ResourceClient;
import edu.zjut.edushare.booking.client.ResourceClient.Resource;
import edu.zjut.edushare.booking.model.Booking;
import edu.zjut.edushare.booking.model.Forms.*;
import edu.zjut.edushare.booking.service.*;
import edu.zjut.edushare.common.Result;
import java.time.*;
import java.util.concurrent.*;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.server.ResponseStatusException;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties={"spring.datasource.url=jdbc:h2:mem:booking;MODE=MySQL;LOCK_TIMEOUT=5000",
        "spring.cloud.nacos.discovery.enabled=false", "booking.usage-token=test-only", "booking.grace-minutes=90"})
@AutoConfigureMockMvc
class BookingTest {
    @Autowired BookingService service;
    @Autowired JdbcTemplate db;
    @Autowired MockMvc mvc;
    @MockBean ResourceClient client;
    @MockBean BeijingTime clock;
    LocalDateTime ten = LocalDateTime.of(2030, 1, 2, 10, 0);
    Review yes = new Review(true, null);

    @BeforeEach void prepare() {
        db.update("DELETE FROM booking_review");
        db.update("DELETE FROM booking");
        db.update("DELETE FROM booking_control");
        when(clock.now()).thenReturn(ten.minusDays(2));
        when(client.detail(1)).thenReturn(Result.ok(new Resource(1L,"相机","EQUIPMENT",2L,true,8,null,null,null)));
        when(client.detail(2)).thenReturn(Result.ok(new Resource(2L,"教室","VENUE",2L,true,null,40,
                LocalTime.of(8,0),LocalTime.of(21,0))));
    }

    Apply camera(int from, int to, int count) {
        return new Apply(1L, ten.plusHours(from), ten.plusHours(to), "实训", count, null);
    }

    Apply room(int from, int to, int people) {
        return new Apply(2L, ten.plusHours(from), ten.plusHours(to), "实验", null, people);
    }

    void error(int status, Runnable action) {
        ResponseStatusException e = assertThrows(ResponseStatusException.class, action::run);
        assertEquals(status, e.getStatusCode().value());
    }

    @Test void crossDayPeakAndAdjacentOrders() {
        service.apply(5, camera(-12,-10,3));
        service.apply(5, camera(-10,1,4));
        service.apply(5, camera(-11,-9,2));
        assertEquals(2, service.available(1, ten.minusHours(11), ten));
        error(409, () -> service.apply(5, camera(-11,0,3)));
        assertEquals("PENDING", service.apply(5, camera(-11,0,2)).status);
        assertEquals(8, service.available(1,ten.plusHours(1),ten.plusHours(2)));
    }

    @Test void venueAndParameterLimits() {
        error(400, () -> service.apply(5, room(-3,0,20)));
        error(400, () -> service.apply(5, room(0,12,20)));
        error(400, () -> service.apply(5, room(0,24,20)));
        error(400, () -> service.apply(5, room(0,1,41)));
        error(400, () -> service.apply(5, room(0,1,0)));
        error(400, () -> service.apply(5, camera(1,1,1)));
        error(400, () -> service.apply(5, camera(-48,0,1)));
        error(400, () -> service.apply(5, camera(0,1,-1)));
        error(400, () -> service.apply(5, new Apply(1L,ten,ten.plusHours(1),"实训",2,3)));
        error(400, () -> service.apply(5, new Apply(1L,ten,ten.plusMinutes(1),"实训",2,null)));
        error(400, () -> service.apply(5, new Apply(1L,ten,ten.plusHours(1)," ",2,null)));
        service.apply(5, room(-2,0,40));
        service.apply(5, room(0,11,1));
        error(409, () -> service.apply(5, room(-1,1,1)));
    }

    @Test void ownerOrgReviewAndRelease() {
        long id = service.apply(5, room(0,1,30)).id;
        assertTrue(service.mine(6).isEmpty());
        assertTrue(service.unit(1).isEmpty());
        assertEquals(1, service.unit(2).size());
        error(403, () -> service.cancel(id,6));
        error(403, () -> service.review(id,7,1,yes));
        error(400, () -> service.review(id,7,2,new Review(false,"  ")));
        service.review(id,7,2,new Review(false,"维修"));
        Booking denied = service.mine(5).get(0);
        assertEquals("维修", denied.reason);
        assertEquals(7L, denied.reviewerId);
        assertEquals("REJECTED", denied.status);
        error(409, () -> service.review(id,7,2,yes));
        long next = service.apply(5, room(0,1,40)).id;
        service.review(next,7,2,yes);
        assertEquals("CANCELLED",service.cancel(next,5).status);
        assertEquals(1, service.available(2,ten,ten.plusHours(1)));
        error(409, () -> service.cancel(next,5));
    }

    @Test void pendingAndApprovedExpiryAtBoundary() {
        long waiting = service.apply(5,camera(0,1,8)).id;
        long approved = service.apply(5,room(0,3,10)).id;
        assertEquals(ten.plusMinutes(90),service.review(approved,7,2,yes).deadline);
        when(clock.now()).thenReturn(ten);
        error(409, () -> service.review(waiting,7,2,yes));
        assertEquals("EXPIRED", service.detail(waiting,2).status);
        error(409, () -> service.cancel(approved,5));
        when(clock.now()).thenReturn(ten.plusMinutes(90));
        error(409, () -> service.start(approved,2));
        assertEquals("EXPIRED", service.mine(5).get(0).status);
    }

    @Test void equipmentAndVenueCannotIssueAgainUntilReturn() {
        for (int type=1; type<=2; type++) {
            when(clock.now()).thenReturn(ten.minusHours(1));
            long first = service.apply(5, type==1 ? camera(0,1,8) : room(0,1,10)).id;
            long second = service.apply(5, type==1 ? camera(1,2,1) : room(1,2,10)).id;
            assertEquals(ten.plusHours(1),service.review(first,7,2,yes).deadline);
            service.review(second,7,2,yes);
            error(409, () -> service.start(first,2));
            error(409, () -> service.end(first,2));
            when(clock.now()).thenReturn(ten);
            error(403, () -> service.start(first,3));
            assertEquals("IN_USE",service.start(first,2).status);
            LocalDateTime late = ten.plusHours(1).plusSeconds(37);
            when(clock.now()).thenReturn(late);
            assertEquals(ten,service.start(first,2).actualStartTime);
            error(409, () -> service.start(second,2));
            assertEquals("COMPLETED",service.end(first,2).status);
            when(clock.now()).thenReturn(late.plusMinutes(1));
            assertEquals(late,service.end(first,2).actualEndTime);
            assertEquals("COMPLETED",service.start(first,2).status);
            assertEquals("IN_USE",service.start(second,2).status);
            assertEquals("COMPLETED",service.end(second,2).status);
        }
    }

    @Test void pausedOrMissingResourceNeverMeansAvailable() {
        long id = service.apply(5, camera(0,1,8)).id;
        service.review(id,7,2,yes);
        when(client.detail(1)).thenReturn(Result.ok(new Resource(1L,"相机","EQUIPMENT",2L,false,8,null,null,null)));
        error(409, () -> service.apply(5,camera(1,2,1)));
        when(clock.now()).thenReturn(ten);
        assertEquals("IN_USE",service.start(id,2).status);
        when(client.detail(1)).thenReturn(null);
        error(503, () -> service.apply(5,camera(1,2,1)));
        assertEquals(1, service.mine(5).size());
    }

    @Test void twoUsersCompeteForLastUnit() throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(2);
        CountDownLatch ready = new CountDownLatch(2);
        Callable<Integer> submit = () -> {
            ready.countDown();
            ready.await(5,TimeUnit.SECONDS);
            try {
                service.apply(Thread.currentThread().getId(),camera(0,1,8));
                return 200;
            } catch (ResponseStatusException e) {
                return e.getStatusCode().value();
            }
        };
        try {
            Future<Integer> a = pool.submit(submit);
            Future<Integer> b = pool.submit(submit);
            int first = a.get(10,TimeUnit.SECONDS);
            int second = b.get(10,TimeUnit.SECONDS);
            assertTrue((first == 200 && second == 409) || (first == 409 && second == 200));
            assertEquals(1,service.unit(2).size());
        } finally {
            pool.shutdownNow();
        }
    }

    @Test void httpIdentityAndStrictNumbers() throws Exception {
        mvc.perform(get("/api/bookings/available").header("X-Role","USER").param("resourceId","1"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value(400));
        String body = """
            {"resourceId":1,"userId":999,"startTime":"2030-01-02T10:00:00","endTime":"2030-01-02T11:00:00",
             "purpose":"演示","quantity":1}
            """;
        mvc.perform(post("/api/bookings").header("X-User-Id",5).header("X-Role","USER")
                .contentType("application/json").content(body.replace(":1}",":1.5}")))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value(400));
        mvc.perform(post("/api/bookings").header("X-User-Id",5).header("X-Role","USER")
                .contentType("application/json").content(body))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.userId").value(5));
        long id = service.mine(5).get(0).id;
        mvc.perform(get("/api/bookings/unit").header("X-Role","USER").header("X-Org-Id",2))
                .andExpect(status().isForbidden());
        mvc.perform(get("/internal/bookings/"+id)).andExpect(status().isForbidden());
        mvc.perform(post("/internal/bookings/"+id+"/start").header("X-Usage-Token","bad").header("X-Org-Id",2))
                .andExpect(status().isForbidden());
        mvc.perform(get("/internal/bookings/"+id).header("X-Usage-Token","test-only").header("X-Org-Id",2))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.status").value("PENDING"));
    }

    @Test void expiredOrderReleasesStockBeforeNextCalculation() {
        long id = service.apply(5,camera(0,4,8)).id;
        when(clock.now()).thenReturn(ten);
        assertEquals(8, service.available(1,ten.plusHours(1),ten.plusHours(2)));
        assertEquals("EXPIRED", service.detail(id,2).status);
        service.apply(6,camera(1,2,8));
        error(404, () -> service.cancel(99999,5));
    }
}
