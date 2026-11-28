package com.flow.one.dto.stock;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * 股票日線行情回應 DTO，對應 {@code stock.daily_prices} 全部欄位。
 */
public record DailyPriceResponse(
        Long id,
        String symbol,
        LocalDate tradeDate,
        BigDecimal openPrice,
        BigDecimal highPrice,
        BigDecimal lowPrice,
        BigDecimal closePrice,
        BigDecimal priceChange,
        Long tradeVolume,
        Long tradeValue,
        Integer transactionCount) {
}
