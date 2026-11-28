package com.flow.one.exception;

import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

@Getter
@RequiredArgsConstructor
public enum ErrorCode {

  STOCK_PRICE_NOT_FOUND(HttpStatus.NOT_FOUND, "查無該日期的股價資料");

  private final HttpStatusCode status;
  private final String defaultMessage;
}
