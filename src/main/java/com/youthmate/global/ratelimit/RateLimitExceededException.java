package com.youthmate.global.ratelimit;

import com.youthmate.global.exception.BusinessException;
import com.youthmate.global.exception.ErrorCode;
import lombok.Getter;

@Getter
public class RateLimitExceededException extends BusinessException {

    private final long retryAfterSeconds;

    public RateLimitExceededException(long retryAfterSeconds) {
        super(ErrorCode.TOO_MANY_REQUESTS);
        this.retryAfterSeconds = retryAfterSeconds;
    }
}
