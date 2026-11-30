package com.youthmate.domain.policy.collect;

import static org.assertj.core.api.Assertions.assertThat;

import com.youthmate.domain.policy.collect.SourceConflicts.AgeRange;
import com.youthmate.domain.policy.entity.PolicyVersion;
import com.youthmate.domain.policy.enums.ApplicationPeriodType;
import java.time.LocalDate;
import org.junit.jupiter.api.Test;

class SourceConflictsTest {

    @Test
    void 나이는_같은_쪽_경계가_2살_이상_다를_때만_충돌이다() {
        assertThat(SourceConflicts.ageDiffers(new AgeRange(19L, 39L), new AgeRange(20L, 38L))).isFalse();
        assertThat(SourceConflicts.ageDiffers(new AgeRange(20L, 23L), new AgeRange(21L, 27L))).isTrue();
        assertThat(SourceConflicts.ageDiffers(new AgeRange(18L, null), new AgeRange(16L, 18L))).isTrue();
        // 한쪽에만 있는 경계나 조건은 비교하지 않는다
        assertThat(SourceConflicts.ageDiffers(new AgeRange(19L, null), new AgeRange(null, 39L))).isFalse();
        assertThat(SourceConflicts.ageDiffers(null, new AgeRange(19L, 39L))).isFalse();
    }

    @Test
    void 신청기간은_둘_다_날짜가_있고_다를_때만_충돌이다() {
        PolicyVersion primary = PolicyVersion.create(null, 1, period(LocalDate.of(2026, 1, 1), LocalDate.of(2026, 3, 31)));

        assertThat(SourceConflicts.periodDiffers(primary,
                period(LocalDate.of(2026, 1, 1), LocalDate.of(2026, 3, 31)))).isFalse();
        assertThat(SourceConflicts.periodDiffers(primary,
                period(LocalDate.of(2026, 1, 1), LocalDate.of(2026, 4, 30)))).isTrue();
        assertThat(SourceConflicts.periodDiffers(primary, period(null, null))).isFalse();
    }

    private static PolicyVersion.Content period(LocalDate start, LocalDate end) {
        return new PolicyVersion.Content("t", null, null, null, null,
                start == null ? ApplicationPeriodType.TO_BE_ANNOUNCED : ApplicationPeriodType.FIXED_PERIOD,
                start, end, null, null);
    }
}
