package com.youthmate.domain.application.entity;

import static com.youthmate.domain.application.enums.ApplicationProgress.APPROVED;
import static com.youthmate.domain.application.enums.ApplicationProgress.PREPARING;
import static com.youthmate.domain.application.enums.ApplicationProgress.SUBMITTED;
import static com.youthmate.domain.application.enums.ApplicationProgress.WITHDRAWN;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.youthmate.global.exception.BusinessException;
import com.youthmate.global.exception.ErrorCode;
import java.time.Duration;
import java.time.Instant;
import org.junit.jupiter.api.Test;

class PolicyApplicationTest {

    private final Instant now = Instant.parse("2026-11-19T03:00:00Z");
    private final Instant earlier = now.minus(Duration.ofHours(2));

    @Test
    void 시작하면_준비_중이고_생성_이력이_남는다() {
        PolicyApplication application = PolicyApplication.start(1L, 10L, now);

        assertThat(application.getStatus()).isEqualTo(PREPARING);
        assertThat(application.getSubmittedAt()).isNull();
        assertThat(application.getHistory()).singleElement().satisfies(h -> {
            assertThat(h.getPreviousStatus()).isNull();
            assertThat(h.getNewStatus()).isEqualTo(PREPARING);
        });
    }

    @Test
    void 제출함으로_바꾸려면_과거_제출_시각이_필요하다() {
        PolicyApplication application = PolicyApplication.start(1L, 10L, now);

        assertError(() -> application.changeStatus(SUBMITTED, null, now), ErrorCode.INVALID_SUBMITTED_AT);
        assertError(() -> application.changeStatus(SUBMITTED, now.plusSeconds(60), now),
                ErrorCode.INVALID_SUBMITTED_AT);

        application.changeStatus(SUBMITTED, earlier, now);
        assertThat(application.getStatus()).isEqualTo(SUBMITTED);
        assertThat(application.getSubmittedAt()).isEqualTo(earlier);
        assertThat(application.getHistory()).hasSize(2);
    }

    @Test
    void 결과를_제출함으로_정정하면_제출_시각을_생략해도_유지된다() {
        PolicyApplication application = PolicyApplication.start(1L, 10L, now);
        application.changeStatus(SUBMITTED, earlier, now);
        application.changeStatus(APPROVED, null, now);

        application.changeStatus(SUBMITTED, null, now);

        assertThat(application.getSubmittedAt()).isEqualTo(earlier);
    }

    @Test
    void 준비_중으로_정정하면_제출_시각을_비운다() {
        PolicyApplication application = PolicyApplication.start(1L, 10L, now);
        application.changeStatus(SUBMITTED, earlier, now);

        application.changeStatus(PREPARING, null, now);

        assertThat(application.getSubmittedAt()).isNull();
        assertThat(application.getHistory()).extracting(ApplicationStatusHistory::getNewStatus)
                .containsExactly(PREPARING, SUBMITTED, PREPARING);
    }

    @Test
    void 철회는_제출_시각을_그대로_두고_이후_전이는_막힌다() {
        PolicyApplication application = PolicyApplication.start(1L, 10L, now);
        application.changeStatus(SUBMITTED, earlier, now);
        application.changeStatus(WITHDRAWN, null, now);

        assertThat(application.getSubmittedAt()).isEqualTo(earlier);
        assertError(() -> application.changeStatus(SUBMITTED, earlier, now), ErrorCode.INVALID_STATUS_TRANSITION);
        assertThat(application.getHistory()).hasSize(3);
    }

    private static void assertError(Runnable action, ErrorCode code) {
        assertThatThrownBy(action::run)
                .isInstanceOfSatisfying(BusinessException.class, e -> assertThat(e.getErrorCode()).isEqualTo(code));
    }
}
