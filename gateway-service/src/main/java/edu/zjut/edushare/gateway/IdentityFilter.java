package edu.zjut.edushare.gateway;

import java.time.Duration;
import java.nio.charset.StandardCharsets;
import com.fasterxml.jackson.databind.JsonNode;
import org.springframework.cloud.gateway.filter.*;
import org.springframework.http.*;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.client.*;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

@Component
public class IdentityFilter implements GlobalFilter {
    private final WebClient client;

    public IdentityFilter(WebClient.Builder builder) {
        client = builder.baseUrl("http://user-service").build();
    }

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, GatewayFilterChain chain) {
        var request = exchange.getRequest();
        String path = request.getURI().getPath();
        // 用户服务直接校验会话。其他服务只接收网关重新写入的身份。
        if (path.startsWith("/api/auth/") || path.startsWith("/api/users") || path.startsWith("/api/orgs")) {
            return chain.filter(exchange);
        }
        String token = request.getHeaders().getFirst(HttpHeaders.AUTHORIZATION);
        if (token == null) return error(exchange, 401, "请先登录");
        return client.get().uri("/api/users/me").header(HttpHeaders.AUTHORIZATION, token)
            .retrieve().bodyToMono(JsonNode.class).timeout(Duration.ofSeconds(5))
            .flatMap(body -> {
                JsonNode user = body.get("data");
                var verified = request.mutate().headers(h -> {
                    h.remove(HttpHeaders.AUTHORIZATION);
                    h.set("X-User-Id", user.get("id").asText());
                    h.set("X-Org-Id", user.get("orgId").asText());
                    h.set("X-Role", user.get("role").asText());
                }).build();
                return chain.filter(exchange.mutate().request(verified).build());
            })
            .onErrorResume(WebClientResponseException.Unauthorized.class, e -> error(exchange, 401, "登录已失效"))
            .onErrorResume(e -> error(exchange, 503, "服务暂不可用"));
    }

    private Mono<Void> error(ServerWebExchange exchange, int code, String message) {
        var response = exchange.getResponse();
        response.setStatusCode(HttpStatus.valueOf(code));
        response.getHeaders().setContentType(MediaType.APPLICATION_JSON);
        String json = "{\"code\":" + code + ",\"message\":\"" + message + "\",\"data\":null}";
        return response.writeWith(Mono.just(response.bufferFactory().wrap(json.getBytes(StandardCharsets.UTF_8))));
    }
}
