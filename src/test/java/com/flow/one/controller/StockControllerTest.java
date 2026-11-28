package com.flow.one.controller;

import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDate;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.http.HttpStatus;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import com.flow.one.config.SecurityConfig;
import com.flow.one.dto.stock.DailyPriceResponse;
import com.flow.one.service.StockService;

@WebMvcTest(StockController.class)
@Import(SecurityConfig.class)
@WithMockUser(authorities = "stock:read")
public class StockControllerTest {

  @Autowired
  private MockMvc mockMvc;

  @MockitoBean // @mock 是java的 可以當作普通 object, mockitoBean 則是一定要放在java bean 的
  private StockService stockService;

  @Test
  void shouldReturn200WhenStockFound() throws Exception {
    var symbol = "2330";
    var tradeDate = LocalDate.of(2026, 10, 1);
    var fakeResponse = new DailyPriceResponse(
        null, symbol, tradeDate, null, null, null, null, null, null, null, null);

    when(stockService.getDailyPrice(symbol, tradeDate)).thenReturn(fakeResponse);

    mockMvc.perform(get("/api/stock/{stockName}", symbol)
        .param("tradeDate", "2026-10-01"))
        .andExpect(status().is(HttpStatus.OK.value()))
        .andExpect(jsonPath("$.success").value(true))
        .andExpect(jsonPath("$.data.symbol").value(symbol))
        .andExpect(jsonPath("$.data.tradeDate").value(tradeDate));
  }
}
