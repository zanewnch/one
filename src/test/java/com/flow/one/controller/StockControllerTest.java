package com.flow.one.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

import java.time.LocalDate;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.assertj.MockMvcTester;

import com.flow.one.dto.stock.DailyPriceResponse;
import com.flow.one.service.StockService;
import com.flow.one.support.ControllerTest;

@ControllerTest(StockController.class)
@WithMockUser(authorities = "stock:read")
public class StockControllerTest {

  @Autowired
  private MockMvcTester mvc;

  @MockitoBean
  private StockService stockService;

  @Test
  void shouldReturn200WhenStockFound() {
    var symbol = "2330";
    var tradeDate = LocalDate.of(2026, 10, 1);
    var fakeResponse = new DailyPriceResponse(
        null, symbol, tradeDate, null, null, null, null, null, null, null, null);

    when(stockService.getDailyPrice(symbol, tradeDate)).thenReturn(fakeResponse);

    var result = mvc.get().uri("/api/stock/{stockName}", symbol)
        .param("tradeDate", "2026-10-01")
        .exchange();

    assertThat(result)
        .hasStatusOk()
        .bodyJson()
        .satisfies(json -> {
          assertThat(json).extractingPath("$.success").isEqualTo(true);
          assertThat(json).extractingPath("$.data")
              .convertTo(DailyPriceResponse.class)
              .satisfies(data -> {
                assertThat(data.symbol()).isEqualTo(symbol);
                assertThat(data.tradeDate()).isEqualTo(tradeDate);
              });
        });
  }
}
