package com.youthmate.global.exception;

import lombok.Getter;

/** 서비스 규칙 위반을 ErrorCode와 함께 알린다. GlobalExceptionHandler가 ProblemDetail로 바꾼다. */
@Getter
public class BusinessException extends RuntimeException {

    private final ErrorCode errorCode;

    public BusinessException(ErrorCode errorCode) {
        super(errorCode.getMessage());
        this.errorCode = errorCode;
    }
}
