package com.youthmate.domain.application.draft;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.sun.net.httpserver.HttpServer;
import com.youthmate.global.exception.BusinessException;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

// 응답하지 않는 가짜 서버로 시간 제한·재시도 설정이 실제 호출에 적용되는지 확인한다(실제 OpenAI 호출 없음)
@SpringBootTest(properties = {"spring.ai.openai.api-key=test-key", "spring.ai.openai.timeout=1s"})
class OpenAiTimeoutTest {

    private static final AtomicInteger REQUESTS = new AtomicInteger();
    private static final HttpServer SERVER = silentServer();

    @Autowired DraftWriter writer;

    @DynamicPropertySource
    static void baseUrl(DynamicPropertyRegistry registry) {
        registry.add("spring.ai.openai.base-url", () -> "http://127.0.0.1:" + SERVER.getAddress().getPort() + "/v1");
    }

    @AfterAll
    static void stop() {
        SERVER.stop(0);
    }

    @Test
    void 응답이_없으면_제한_시간_뒤_한_번만_재시도하고_포기한다() {
        var input = new DraftInput(new DraftInput.PolicyPart("정책", null, null, null, null), List.of(), null);
        long started = System.nanoTime();

        assertThatThrownBy(() -> writer.writeCommon(input)).isInstanceOf(BusinessException.class);

        assertThat(REQUESTS).hasValue(2);
        assertThat(Duration.ofNanos(System.nanoTime() - started)).isLessThan(Duration.ofSeconds(8));
    }

    private static HttpServer silentServer() {
        try {
            HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
            server.setExecutor(Executors.newCachedThreadPool(task -> {
                Thread thread = new Thread(task);
                thread.setDaemon(true);
                return thread;
            }));
            server.createContext("/", exchange -> {
                REQUESTS.incrementAndGet();
                try {
                    Thread.sleep(60_000);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
            });
            server.start();
            return server;
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }
}
