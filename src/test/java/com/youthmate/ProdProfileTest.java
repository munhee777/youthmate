package com.youthmate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.youthmate.domain.user.config.AuthProperties;
import com.youthmate.global.config.SpaWebConfig;
import com.youthmate.support.RedisTestCleaner;
import java.io.IOException;
import java.net.Socket;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.test.context.ActiveProfiles;

// X-Forwarded-For 처리는 서블릿 컨테이너가 하므로 MockMvc가 아니라 실제 포트로 확인한다
// 메일 포트를 닫힌 곳으로 둬서 메일 상태가 health에 섞이면 실패하게 한다
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {"APP_DOMAIN=youthmate.example", "spring.mail.port=1"})
@ActiveProfiles("prod")
class ProdProfileTest {

    @LocalServerPort int port;
    @Autowired StringRedisTemplate redis;
    @Autowired AuthProperties authProperties;

    private final HttpClient client = HttpClient.newHttpClient();

    @BeforeEach
    @AfterEach
    void clearRateLimits() {
        RedisTestCleaner.clearRateLimits(redis);
    }

    @Test
    void 헬스_체크는_로그인_없이_상태만_보여준다() throws Exception {
        for (String path : new String[] {"/actuator/health", "/actuator/health/liveness", "/actuator/health/readiness"}) {
            HttpResponse<String> response = get(path);
            assertThat(response.statusCode()).as(path).isEqualTo(200);
            assertThat(response.body()).contains("\"UP\"").doesNotContain("components", "details");
        }
        for (String path : new String[] {"/actuator", "/actuator/env", "/actuator/info", "/api/profile"}) {
            assertThat(get(path).statusCode()).as(path).isEqualTo(401);
        }
    }

    @Test
    void 화면_경로는_새로고침해도_index_html이_열린다() throws Exception {
        for (String pattern : SpaWebConfig.SCREEN_PATHS) {
            String path = pattern.replace("*", "1");
            HttpResponse<String> response = get(path + "?token=abc");
            assertThat(response.statusCode()).as(path).isEqualTo(200);
            assertThat(response.body()).as(path).contains("id=\"root\"");
        }
    }

    @Test
    void 브라우저로_없는_화면_주소를_열면_앱을_404로_내려준다() throws Exception {
        for (String path : new String[] {"/no-such-page", "/policies/1/none", "/applications/1/none"}) {
            HttpResponse<String> response = getPage(path);
            assertThat(response.statusCode()).as(path).isEqualTo(404);
            assertThat(response.body()).as(path).contains("id=\"root\"");
        }
        // 브라우저 화면 요청이 아니면 앱을 주지 않는다
        HttpResponse<String> api = get("/no-such-page");
        assertThat(api.statusCode()).isEqualTo(404);
        assertThat(api.body()).doesNotContain("id=\"root\"");
    }

    @Test
    void 화면_주소를_열어도_API와_운영_엔드포인트는_계속_로그인이_필요하다() throws Exception {
        for (String path : new String[] {"/api/no-such", "/api/users/me", "/%61pi/users/me", "/api", "/actuator/env", "/%61ctuator/env", "/actuator", "/%77ebjars/swagger-ui/", "/webjars/swagger-ui/",
                "/no-such.html"}) {
            HttpResponse<String> response = getPage(path);
            assertThat(response.statusCode()).as(path).isEqualTo(401);
            assertThat(response.body()).as(path).doesNotContain("id=\"root\"");
        }
    }

    @Test
    void API_문서를_주지_않는다() throws Exception {
        for (String path : new String[] {"/v3/api-docs", "/v3/api-docs/swagger-config", "/swagger-ui.html",
                "/swagger-ui/index.html", "/webjars/swagger-ui/index.html"}) {
            HttpResponse<String> response = get(path);
            assertThat(response.statusCode()).as(path).isIn(401, 404);
            assertThat(response.body()).as(path).doesNotContain("openapi", "Swagger UI", "id=\"root\"");
        }
    }

    @Test
    void 메일_링크는_운영_도메인으로_만든다() {
        assertThat(authProperties.emailVerificationUrl()).isEqualTo("https://youthmate.example/verify-email");
        assertThat(authProperties.passwordResetUrl()).isEqualTo("https://youthmate.example/reset-password");
    }

    @Test
    void 도메인이_없으면_설정을_만들지_못한다() {
        for (String url : new String[] {"https://${APP_DOMAIN}/verify-email", "https:///verify-email"}) {
            assertThatThrownBy(() -> new AuthProperties(url, null, null, null, null, url, null)).as(url)
                    .isInstanceOfAny(IllegalArgumentException.class, IllegalStateException.class);
        }
    }

    @Test
    void 화면_자산은_로그인_없이_접근한다() throws Exception {
        for (String path : new String[] {"/assets/none.js", "/favicon.svg", "/icons/none.png"}) {
            assertThat(get(path).statusCode()).as(path).isNotEqualTo(401);
        }
    }

    @Test
    void 요청_제한은_프록시가_덧붙인_IP로_센다() throws Exception {
        for (int i = 0; i < 20; i++) {
            assertThat(login("203.0.113.1")).isEqualTo(401);
        }
        assertThat(login("203.0.113.1")).isEqualTo(429);
        // 클라이언트가 앞에 끼워 넣은 값은 무시한다
        assertThat(login("198.51.100.7, 203.0.113.1")).isEqualTo(429);
        assertThat(login("203.0.113.2")).isEqualTo(401);
    }

    private HttpResponse<String> get(String path) throws IOException, InterruptedException {
        return client.send(HttpRequest.newBuilder(uri(path)).build(), HttpResponse.BodyHandlers.ofString());
    }

    private HttpResponse<String> getPage(String path) throws IOException, InterruptedException {
        HttpRequest request = HttpRequest.newBuilder(uri(path)).header("Accept", "text/html,application/xhtml+xml").build();
        return client.send(request, HttpResponse.BodyHandlers.ofString());
    }

    private int login(String forwardedFor) throws IOException, InterruptedException {
        HttpRequest request = HttpRequest.newBuilder(uri("/api/auth/login"))
                .header("Content-Type", "application/json")
                .header("X-Forwarded-For", forwardedFor)
                .POST(HttpRequest.BodyPublishers.ofString(
                        "{\"email\": \"prod-%s@test.com\", \"password\": \"Passw0rd!\"}".formatted(UUID.randomUUID())))
                .build();
        return client.send(request, HttpResponse.BodyHandlers.discarding()).statusCode();
    }

    private URI uri(String path) {
        return URI.create("http://localhost:" + port + path);
    }

    @Test
    void 깨진_퍼센트_인코딩은_400이고_오류_문구는_한국어다() throws Exception {
        for (String query : new String[] {"keyword=%FF", "keyword=%ZZ", "keyword=%00", "regionCode=%00", "size=1000",
                "page=abc", "keyword=" + "a".repeat(101)}) {
            assertProblem(rawGet("/api/policies?" + query), 400, "요청 형식이 올바르지 않습니다.");
        }
        assertProblem(rawGet("/api/policies/abc"), 400, "요청 형식이 올바르지 않습니다.");
        assertProblem(rawGet("/api/policies/1/none"), 404, "요청한 주소를 찾을 수 없습니다.");
        assertProblem(rawGet("/api/auth/login"), 401, "로그인이 필요합니다.");
        HttpRequest text = HttpRequest.newBuilder(uri("/api/auth/login")).header("Content-Type", "text/plain")
                .POST(HttpRequest.BodyPublishers.ofString("x")).build();
        HttpResponse<String> unsupported = client.send(text, HttpResponse.BodyHandlers.ofString());
        assertProblem(unsupported.statusCode() + " " + unsupported.body(), 415, "요청 형식이 올바르지 않습니다.");
    }

    private static void assertProblem(String response, int status, String detail) {
        assertThat(response).containsPattern("^(HTTP/1.1 )?" + status).contains("\"detail\":\"" + detail + "\"", "\"code\":");
    }

    // java.net.URI는 %ZZ를 만들지 못해 소켓으로 직접 보낸다
    private String rawGet(String target) throws IOException {
        try (Socket socket = new Socket("localhost", port)) {
            socket.getOutputStream().write(("GET " + target + " HTTP/1.1\r\nHost: localhost\r\nConnection: close\r\n\r\n")
                    .getBytes(StandardCharsets.US_ASCII));
            return new String(socket.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
        }
    }
}
