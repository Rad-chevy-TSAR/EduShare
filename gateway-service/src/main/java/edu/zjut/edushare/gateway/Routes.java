package edu.zjut.edushare.gateway;

import org.springframework.cloud.gateway.route.*;
import org.springframework.cloud.gateway.route.builder.RouteLocatorBuilder;
import org.springframework.cloud.client.loadbalancer.LoadBalanced;
import org.springframework.context.annotation.*;
import org.springframework.web.reactive.function.client.WebClient;

@Configuration
public class Routes {
    @Bean
    @LoadBalanced
    WebClient.Builder userClient() {
        return WebClient.builder();
    }

    @Bean
    RouteLocator api(RouteLocatorBuilder builder) {
        return builder.routes()
            .route("users", r -> r.path("/api/auth/**", "/api/users/**", "/api/orgs/**").uri("lb://user-service"))
            .route("resources", r -> r.path("/api/resources/**").uri("lb://resource-service"))
            .route("bookings", r -> r.path("/api/bookings/**").uri("lb://booking-service"))
            .route("usages", r -> r.path("/api/usages/**").uri("lb://usage-service"))
            .build();
    }
}
