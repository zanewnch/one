package com.flow.one.exception;

import java.time.Instant;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

import lombok.extern.slf4j.Slf4j;

@Slf4j
@RestControllerAdvice
public class GlobalExceptionHandler extends ResponseEntityExceptionHandler {

  @ExceptionHandler(BusinessException.class)
  public ProblemDetail handleBusinessException(BusinessException ex) {
    ErrorCode errorCode = ex.getErrorCode();

    log.warn("BusinessException [{}]: {}", errorCode.name(), ex.getMessage());

    ProblemDetail pd = ProblemDetail.forStatusAndDetail(errorCode.getStatus(), ex.getMessage());

    pd.setProperty("errorCode", errorCode.name());
    pd.setProperty("timestamp", Instant.now());

    return pd;
  }

  @ExceptionHandler(Exception.class)
  public ProblemDetail handleException(Exception ex) {
    log.error("unhandle exception", ex);

    ProblemDetail pd = ProblemDetail.forStatusAndDetail(HttpStatus.INTERNAL_SERVER_ERROR, "系統發生未預期錯誤，請稍後再試");
    pd.setProperty("timestamp", Instant.now());

    return pd;
  }

}
