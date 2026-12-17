package com.youthmate.domain.application.enums;

import java.util.EnumSet;
import java.util.Set;

public enum ApplicationProgress {
    PREPARING, SUBMITTED, APPROVED, REJECTED, WITHDRAWN;

    public boolean canChangeTo(ApplicationProgress next) {
        return allowedNext().contains(next);
    }

    // 정방향 + 제한된 정정. WITHDRAWN은 종료 상태
    private Set<ApplicationProgress> allowedNext() {
        return switch (this) {
            case PREPARING -> EnumSet.of(SUBMITTED, WITHDRAWN);
            case SUBMITTED -> EnumSet.of(APPROVED, REJECTED, WITHDRAWN, PREPARING);
            case APPROVED, REJECTED -> EnumSet.of(SUBMITTED, PREPARING);
            case WITHDRAWN -> EnumSet.noneOf(ApplicationProgress.class);
        };
    }
}
