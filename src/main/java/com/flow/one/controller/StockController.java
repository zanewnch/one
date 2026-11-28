package com.flow.one.controller;

import com.flow.one.dto.ApiResponse;
import com.flow.one.dto.stock.DailyPriceResponse;
import com.flow.one.service.StockService;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDate;
import java.util.Optional;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;

@Slf4j
@RequiredArgsConstructor
@RestController
@RequestMapping("/api/stock")
public class StockController {
  private final StockService stockService;

  /* TODO: 這邊還需要做錯誤處理 但是先不用 */
  @GetMapping("{stockName}")
  @PreAuthorize("hasAuthority('stock:read')")
  public ApiResponse<DailyPriceResponse> getDailyPrice(@PathVariable @NotBlank String stockName,
      @RequestParam @NotNull LocalDate tradeDate) {
    DailyPriceResponse result = stockService.getDailyPrice(stockName, tradeDate);

    return ApiResponse.ok(result);
  }
}
