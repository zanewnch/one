package com.flow.one.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.flow.one.dto.stock.DailyPriceResponse;
import com.flow.one.repository.DailyPriceRepository;

@ExtendWith(MockitoExtension.class)
class StockServiceTest {
  @Mock
  private DailyPriceRepository dailyPriceRepository;

  @InjectMocks
  private StockService stockService;

  @Test
  void shouldReturnDailyPriceWhenFound() {
    var symbol = "2330";
    var tradeDate = LocalDate.of(2026, 10, 1);

    var expected = new DailyPriceResponse(
        1L, symbol, tradeDate,
        BigDecimal.TEN, BigDecimal.TEN, BigDecimal.TEN, BigDecimal.TEN,
        BigDecimal.TEN, 1000L, 10000L, 50);

    when(dailyPriceRepository.getDailyPrice(symbol, tradeDate)).thenReturn(Optional.of(expected));

    /*  */
    var actual = stockService.getDailyPrice(symbol, tradeDate);

    assertEquals(expected, actual);
  }
}
