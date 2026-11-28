package com.flow.one.repository;

import static com.flow.one.jooq.stock.Tables.DAILY_PRICES;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import org.jooq.DSLContext;
import org.springframework.stereotype.Repository;
import com.flow.one.dto.stock.DailyPriceResponse;

import lombok.RequiredArgsConstructor;

/**
 * {@code stock.daily_prices} 資料存取類別。
 */
@RequiredArgsConstructor
@Repository
public class DailyPriceRepository {

  private final DSLContext dsl;

  public Optional<DailyPriceResponse> getDailyPrice(String stockName, LocalDate tradeDate) {
    var sql = """
        select * from stock.daily_prices where symbol = ? and trade_date = ?
        """;
    var result = dsl.resultQuery(sql, stockName, tradeDate)
        .fetchOptionalInto(DailyPriceResponse.class);

    return result;

  }

  public List<DailyPriceResponse> getAlldailyPrice() {
    var sql = """
        select * from stock.daily_prices
        """;
    return dsl.resultQuery(sql).fetchInto(DailyPriceResponse.class);
  }

}
