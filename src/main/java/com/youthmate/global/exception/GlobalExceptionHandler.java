package com.youthmate.global.exception;

import com.youthmate.global.ratelimit.RateLimitExceededException;
import jakarta.servlet.http.HttpServletRequest;
import java.io.IOException;
import java.sql.SQLException;
import java.util.List;
import java.util.Map;
import lombok.extern.slf4j.Slf4j;
import org.apache.tomcat.util.http.InvalidParameterException;
import org.jspecify.annotations.Nullable;
import org.springframework.core.NestedExceptionUtils;
import org.springframework.core.io.ClassPathResource;
import org.springframework.core.io.Resource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.ServletWebRequest;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;
import org.springframework.web.servlet.resource.NoResourceFoundException;

@Slf4j
@RestControllerAdvice
public class GlobalExceptionHandler extends ResponseEntityExceptionHandler {

    private static final String CODE = "code";
    private static final Resource INDEX_HTML = new ClassPathResource("static/index.html");

    @ExceptionHandler(BusinessException.class)
    public ProblemDetail handleBusiness(BusinessException e) {
        return problem(e.getErrorCode());
    }

    @ExceptionHandler(RateLimitExceededException.class)
    public ResponseEntity<ProblemDetail> handleRateLimit(RateLimitExceededException e) {
        return ResponseEntity.status(e.getErrorCode().getStatus())
                .header(HttpHeaders.RETRY_AFTER, String.valueOf(e.getRetryAfterSeconds()))
                .body(problem(e.getErrorCode()));
    }

    // 깨진 퍼센트 인코딩(%FF, %ZZ)
    @ExceptionHandler(InvalidParameterException.class)
    public ProblemDetail handleInvalidParameter() {
        return problem(ErrorCode.INVALID_REQUEST);
    }

    @ExceptionHandler(Exception.class)
    public ProblemDetail handleUnexpected(Exception e) {
        // 널 문자는 PostgreSQL 글자로 저장할 수 없다. 입력마다 막는 대신 DB의 거부(22021)를 한곳에서 400으로 바꾼다
        if (NestedExceptionUtils.getRootCause(e) instanceof SQLException sql && "22021".equals(sql.getSQLState())) {
            return problem(ErrorCode.INVALID_REQUEST);
        }
        log.error("처리하지 못한 예외", e);
        return problem(ErrorCode.INTERNAL_ERROR);
    }

    @Override
    protected @Nullable ResponseEntity<Object> handleMethodArgumentNotValid(
            MethodArgumentNotValidException ex, HttpHeaders headers, HttpStatusCode status, WebRequest request) {
        ProblemDetail body = problem(ErrorCode.INVALID_INPUT);
        List<Map<String, String>> errors = ex.getBindingResult().getFieldErrors().stream()
                .map(f -> Map.of("field", f.getField(),
                        "message", f.getDefaultMessage() == null ? "" : f.getDefaultMessage()))
                .toList();
        body.setProperty("errors", errors);
        return ResponseEntity.status(body.getStatus()).body(body);
    }

    @Override
    protected @Nullable ResponseEntity<Object> handleExceptionInternal(
            Exception ex, @Nullable Object body, HttpHeaders headers, HttpStatusCode statusCode, WebRequest request) {
        ErrorCode code = statusCode.is4xxClientError() ? ErrorCode.INVALID_REQUEST : ErrorCode.INTERNAL_ERROR;
        // detail은 화면에 그대로 나가므로 프레임워크의 영어·내부 메시지를 쓰지 않는다
        ProblemDetail detail = ProblemDetail.forStatusAndDetail(statusCode,
                statusCode.isSameCodeAs(HttpStatus.NOT_FOUND) ? "요청한 주소를 찾을 수 없습니다." : code.getMessage());
        detail.setProperty(CODE, code.name());
        return super.handleExceptionInternal(ex, detail, headers, statusCode, request);
    }

    // 브라우저가 없는 화면 주소를 열면 JSON 대신 앱을 404로 내려 앱의 "페이지를 찾을 수 없어요" 화면을 보여 준다
    @Override
    protected @Nullable ResponseEntity<Object> handleNoResourceFoundException(
            NoResourceFoundException ex, HttpHeaders headers, HttpStatusCode status, WebRequest request) {
        if (request instanceof ServletWebRequest servlet && wantsScreen(servlet.getRequest()) && INDEX_HTML.exists()) {
            try {
                return ResponseEntity.status(HttpStatus.NOT_FOUND).contentType(MediaType.TEXT_HTML)
                        .body(INDEX_HTML.getContentAsByteArray());
            } catch (IOException e) {
                log.warn("index.html을 읽지 못함: {}", e.getMessage());
            }
        }
        return super.handleNoResourceFoundException(ex, headers, status, request);
    }

    private static boolean wantsScreen(HttpServletRequest request) {
        String accept = request.getHeader(HttpHeaders.ACCEPT);
        return !request.getRequestURI().startsWith("/api/") && accept != null && accept.contains(MediaType.TEXT_HTML_VALUE);
    }

    private ProblemDetail problem(ErrorCode code) {
        ProblemDetail detail = ProblemDetail.forStatusAndDetail(code.getStatus(), code.getMessage());
        detail.setProperty(CODE, code.name());
        return detail;
    }
}
