package com.youthmate.domain.application.enums;

import static com.youthmate.domain.application.enums.ApplicationProgress.APPROVED;
import static com.youthmate.domain.application.enums.ApplicationProgress.PREPARING;
import static com.youthmate.domain.application.enums.ApplicationProgress.REJECTED;
import static com.youthmate.domain.application.enums.ApplicationProgress.SUBMITTED;
import static com.youthmate.domain.application.enums.ApplicationProgress.WITHDRAWN;
import static org.assertj.core.api.Assertions.assertThat;

import java.util.EnumSet;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;

class ApplicationProgressTest {

    private static final Map<ApplicationProgress, Set<ApplicationProgress>> ALLOWED = Map.of(
            PREPARING, EnumSet.of(SUBMITTED, WITHDRAWN),
            SUBMITTED, EnumSet.of(APPROVED, REJECTED, WITHDRAWN, PREPARING),
            APPROVED, EnumSet.of(SUBMITTED, PREPARING),
            REJECTED, EnumSet.of(SUBMITTED, PREPARING),
            WITHDRAWN, EnumSet.noneOf(ApplicationProgress.class));

    @Test
    void 모든_상태_조합이_확정된_전이표와_같다() {
        for (ApplicationProgress from : ApplicationProgress.values()) {
            for (ApplicationProgress to : ApplicationProgress.values()) {
                assertThat(from.canChangeTo(to))
                        .as("%s -> %s", from, to)
                        .isEqualTo(ALLOWED.get(from).contains(to));
            }
        }
    }
}
