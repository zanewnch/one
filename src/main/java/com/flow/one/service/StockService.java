package com.flow.one.service;

import java.time.LocalDate;
import java.util.Optional;
import java.util.concurrent.Executor;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.client.HttpStatusCodeException;
import org.springframework.web.server.ResponseStatusException;

import com.flow.one.dto.stock.DailyPriceResponse;
import com.flow.one.exception.BusinessException;
import com.flow.one.exception.ErrorCode;
import com.flow.one.repository.DailyPriceRepository;
import com.flow.one.repository.PositionRepository;
import com.flow.one.repository.StockRepository;
import com.flow.one.repository.TradeOrderRepository;
import com.flow.one.repository.TradingAccountRepository;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Slf4j
@RequiredArgsConstructor
@Service
public class StockService {

  private final StockRepository stockRepository;
  private final DailyPriceRepository dailyPriceRepository;
  private final TradingAccountRepository tradingAccountRepository;
  private final TradeOrderRepository tradeOrderRepository;
  private final PositionRepository positionRepository;

  public DailyPriceResponse getDailyPrice(String stockName, LocalDate tradeDate) {
    return dailyPriceRepository.getDailyPrice(stockName, tradeDate)
        .orElseThrow(() -> new BusinessException(ErrorCode.STOCK_PRICE_NOT_FOUND));
  }

  public void syntaxTest() {
    try (var executor = Executors.newVirtualThreadPerTaskExecutor()) {
      executor.execute(() -> {
        System.out.println("hello");
      });

      // 需要再複習
      Future<String> result = executor.submit(() -> {
        Thread.sleep(100);
        return "完成";
      });

      System.out.println(result.get());

    } catch (Exception e) {
      log.error("Exception", e);
    }
  }
}
