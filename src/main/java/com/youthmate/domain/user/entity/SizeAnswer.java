package com.youthmate.domain.user.entity;

import com.youthmate.domain.user.enums.ProfileInputStatus;

public record SizeAnswer(ProfileInputStatus status, Integer size) {

    public static final SizeAnswer NOT_ANSWERED = new SizeAnswer(ProfileInputStatus.NOT_ANSWERED, null);

    public boolean isConsistent() {
        return status == ProfileInputStatus.PROVIDED ? size != null : size == null;
    }
}
