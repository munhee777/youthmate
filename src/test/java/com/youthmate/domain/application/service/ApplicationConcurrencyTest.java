package com.youthmate.domain.application.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.youthmate.global.exception.BusinessException;
import com.youthmate.global.exception.ErrorCode;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;

// 실제 커밋된 데이터로 동시 요청을 재현해야 하므로 테스트 트랜잭션 없이 실행하고 직접 정리
@SpringBootTest
class ApplicationConcurrencyTest {

    @Autowired ApplicationService applicationService;
    @Autowired JdbcTemplate jdbc;

    private Long userId;
    private Long policyId;

    @AfterEach
    void tearDown() {
        jdbc.update("DELETE FROM users WHERE id = ?", userId);
        jdbc.update("DELETE FROM policy_versions WHERE policy_id = ?", policyId);
        jdbc.update("DELETE FROM policies WHERE id = ?", policyId);
    }

    @Test
    void 같은_사용자가_동시에_시작해도_진행_중_신청은_하나만_생긴다() throws Exception {
        userId = jdbc.queryForObject("INSERT INTO users DEFAULT VALUES RETURNING id", Long.class);
        policyId = jdbc.queryForObject("INSERT INTO policies DEFAULT VALUES RETURNING id", Long.class);
        jdbc.update("""
                INSERT INTO policy_versions (policy_id, version_no, title, region_scope_type, application_period_type)
                VALUES (?, 1, '동시성', 'NATIONWIDE', 'ALWAYS_OPEN')""", policyId);

        int threads = 5;
        CountDownLatch ready = new CountDownLatch(1);
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        List<Future<ErrorCode>> results = new ArrayList<>();
        for (int i = 0; i < threads; i++) {
            results.add(pool.submit(() -> {
                ready.await();
                try {
                    applicationService.start(userId, policyId);
                    return null;
                } catch (BusinessException e) {
                    return e.getErrorCode();
                }
            }));
        }
        ready.countDown();
        List<ErrorCode> errors = new ArrayList<>();
        for (Future<ErrorCode> f : results) {
            errors.add(f.get());
        }
        pool.shutdown();

        assertThat(errors).filteredOn(e -> e == null).hasSize(1);
        assertThat(errors).filteredOn(e -> e != null).containsOnly(ErrorCode.APPLICATION_IN_PROGRESS);
        assertThat(jdbc.queryForObject("SELECT count(*) FROM policy_applications WHERE user_id = ?", Long.class, userId))
                .isEqualTo(1);
    }
}
