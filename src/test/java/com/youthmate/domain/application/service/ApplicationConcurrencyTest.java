package com.youthmate.domain.application.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.youthmate.domain.application.dto.ChangeStatusRequest;
import com.youthmate.domain.application.enums.ApplicationProgress;
import com.youthmate.domain.eligibility.service.EligibilityService;
import com.youthmate.domain.user.dto.ProfileRequest;
import com.youthmate.domain.user.enums.EmploymentStatus;
import com.youthmate.domain.user.service.AiConsentService;
import com.youthmate.domain.user.service.PasswordResetService;
import com.youthmate.domain.user.service.ProfileService;
import com.youthmate.domain.user.service.SignupService;
import com.youthmate.global.exception.BusinessException;
import com.youthmate.global.exception.ErrorCode;
import java.sql.SQLException;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import java.util.function.IntFunction;

// 실제 커밋된 데이터로 동시 요청을 재현해야 하므로 테스트 트랜잭션 없이 실행하고 직접 정리
@SpringBootTest
class ApplicationConcurrencyTest {

    @Autowired ApplicationService applicationService;
    @Autowired DraftService draftService;
    @Autowired ProfileService profileService;
    @Autowired EligibilityService eligibilityService;
    @Autowired AiConsentService aiConsentService;
    @Autowired SignupService signupService;
    @Autowired PasswordResetService passwordResetService;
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

    @Test
    void 상태_변경이_겹쳐도_한_번만_바뀌고_이력도_하나만_남는다() throws Exception {
        long applicationId = startApplication();

        List<Object> results = concurrently(8, i -> applicationService.changeStatus(userId, applicationId,
                new ChangeStatusRequest(i % 2 == 0 ? ApplicationProgress.WITHDRAWN : ApplicationProgress.SUBMITTED,
                        Instant.now().minusSeconds(60))));

        assertThat(results).filteredOn(r -> r != OK).containsOnly(ErrorCode.INVALID_STATUS_TRANSITION);
        List<String> previous = jdbc.queryForList("""
                SELECT previous_status FROM application_status_history
                WHERE application_id = ? AND previous_status IS NOT NULL""", String.class, applicationId);
        assertThat(previous).doesNotHaveDuplicates().hasSize((int) results.stream().filter(r -> r == OK).count());
        // 마지막에 취소됐다면 되살아나지 않는다
        assertThat(jdbc.queryForObject("SELECT status FROM policy_applications WHERE id = ?", String.class, applicationId))
                .isEqualTo(jdbc.queryForObject("""
                        SELECT new_status FROM application_status_history WHERE application_id = ?
                        ORDER BY id DESC LIMIT 1""", String.class, applicationId));
    }

    @Test
    void 메모_저장과_상태_변경이_겹쳐도_취소가_되돌아가지_않는다() throws Exception {
        long applicationId = startApplication();

        concurrently(8, i -> {
            if (i == 4) {
                applicationService.changeStatus(userId, applicationId,
                        new ChangeStatusRequest(ApplicationProgress.WITHDRAWN, null));
            } else {
                draftService.saveNote(userId, applicationId, "메모" + i);
            }
            return null;
        });

        assertThat(jdbc.queryForObject("SELECT status FROM policy_applications WHERE id = ?", String.class, applicationId))
                .isEqualTo("WITHDRAWN");
    }

    @Test
    void 커밋_때_드러나는_메모의_널_문자도_DB_오류_코드로_구분된다() {
        long applicationId = startApplication();

        assertThatThrownBy(() -> draftService.saveNote(userId, applicationId, "a\0b"))
                .rootCause().isInstanceOfSatisfying(SQLException.class,
                        e -> assertThat(e.getSQLState()).isEqualTo("22021"));
    }

    @Test
    void 공고_문항을_겹쳐_추가해도_10개를_넘지_않고_겹쳐_지우면_한_번만_지워진다() throws Exception {
        long applicationId = startApplication();

        List<Object> added = concurrently(16, i -> draftService.addCustom(userId, applicationId, "문항" + i, null));
        assertThat(added).filteredOn(r -> r == OK).hasSize(DraftService.MAX_CUSTOM_QUESTIONS);
        assertThat(added).filteredOn(r -> r != OK).containsOnly(ErrorCode.DRAFT_QUESTION_LIMIT);

        long draftId = jdbc.queryForObject("SELECT min(id) FROM application_drafts WHERE application_id = ?",
                Long.class, applicationId);
        List<Object> deleted = concurrently(5, i -> {
            draftService.deleteCustom(userId, applicationId, draftId);
            return null;
        });
        assertThat(deleted).filteredOn(r -> r == OK).hasSize(1);
        assertThat(deleted).filteredOn(r -> r != OK).containsOnly(ErrorCode.DRAFT_NOT_FOUND);
    }

    @Test
    void 처음_프로필_저장과_판정과_AI_동의가_겹쳐도_모두_성공한다() throws Exception {
        startApplication();

        assertThat(concurrently(8, i -> profileService.save(userId, new ProfileRequest(LocalDate.of(2000, 1, 1),
                "1121500000", EmploymentStatus.STUDENT, null, null, null, null, null, null, null, null))))
                .containsOnly(OK);
        assertThat(concurrently(8, i -> eligibilityService.assess(userId, policyId))).containsOnly(OK);
        assertThat(concurrently(8, i -> {
            aiConsentService.agree(userId);
            return null;
        })).containsOnly(OK);
    }

    @Test
    void 같은_이메일_가입이_겹쳐도_모두_같은_응답이고_계정은_하나다() throws Exception {
        String email = "race-" + UUID.randomUUID() + "@test.com";

        assertThat(concurrently(5, i -> {
            signupService.signup(email, "Passw0rd!");
            return null;
        })).containsOnly(OK);

        userId = jdbc.queryForObject("SELECT user_id FROM user_auth_identities WHERE login_email_normalized = ?",
                Long.class, email);
        // 밀린 가입이 만든 사용자는 남지 않는다
        assertThat(jdbc.queryForObject("""
                SELECT count(*) FROM users u WHERE u.id > ?
                AND NOT EXISTS (SELECT 1 FROM user_auth_identities i WHERE i.user_id = u.id)""", Long.class, userId - 5))
                .isZero();
    }

    @Test
    void 같은_재설정_링크를_겹쳐_보내면_한_번만_성공한다() throws Exception {
        userId = jdbc.queryForObject("INSERT INTO users DEFAULT VALUES RETURNING id", Long.class);
        jdbc.update("""
                INSERT INTO user_auth_identities (user_id, provider, provider_subject, login_email_normalized,
                    password_hash, email_verified_at) VALUES (?, 'LOCAL', ?, ?, 'x', now())""",
                userId, String.valueOf(userId), "race-" + UUID.randomUUID() + "@test.com");
        String raw = "race-" + UUID.randomUUID();
        jdbc.update("""
                INSERT INTO auth_email_tokens (identity_id, purpose, token_hash, expires_at)
                SELECT id, 'PASSWORD_RESET', encode(sha256(convert_to(?, 'UTF8')), 'hex'), now() + interval '10 minutes'
                FROM user_auth_identities WHERE user_id = ?""", raw, userId);

        List<Object> results = concurrently(5, i -> {
            passwordResetService.confirm(raw, "NewPassw0rd!" + i);
            return null;
        });

        assertThat(results).filteredOn(r -> r == OK).hasSize(1);
        assertThat(results).filteredOn(r -> r != OK).containsOnly(ErrorCode.INVALID_EMAIL_TOKEN);
    }

    private static final String OK = "OK";

    // 성공은 OK, 업무 오류는 ErrorCode로 모은다. 그 밖의 예외는 그대로 담아 단언에서 드러나게 한다
    private static List<Object> concurrently(int threads, IntFunction<Object> task) throws Exception {
        CyclicBarrier start = new CyclicBarrier(threads);
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        List<Future<Object>> futures = new ArrayList<>();
        for (int i = 0; i < threads; i++) {
            int index = i;
            futures.add(pool.submit(() -> {
                start.await();
                try {
                    task.apply(index);
                    return OK;
                } catch (BusinessException e) {
                    return e.getErrorCode();
                } catch (RuntimeException e) {
                    return e;
                }
            }));
        }
        pool.shutdown();
        List<Object> results = new ArrayList<>();
        for (Future<Object> future : futures) {
            results.add(future.get());
        }
        return results;
    }

    private long startApplication() {
        userId = jdbc.queryForObject("INSERT INTO users DEFAULT VALUES RETURNING id", Long.class);
        policyId = jdbc.queryForObject("INSERT INTO policies DEFAULT VALUES RETURNING id", Long.class);
        jdbc.update("""
                INSERT INTO policy_versions (policy_id, version_no, title, region_scope_type, application_period_type)
                VALUES (?, 1, '동시성', 'NATIONWIDE', 'ALWAYS_OPEN')""", policyId);
        return applicationService.start(userId, policyId).application().id();
    }
}
