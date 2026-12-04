package com.example.tradeorder.api;

import com.example.tradeorder.matching.MatchingEngine;
import com.example.tradeorder.matching.BookOrder;
import com.example.tradeorder.matching.BookSide;
import com.example.tradeorder.matching.OrderBookDepth;
import com.example.tradeorder.matching.PriceLevel;
import com.example.tradeorder.stock.Stock;
import com.example.tradeorder.stock.StockService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.security.test.context.support.WithMockUser;
import com.example.tradeorder.security.SecurityConfiguration;

import java.math.BigDecimal;
import java.util.List;

import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(com.example.tradeorder.stock.StockController.class)
@Import({MatchingEngine.class, SecurityConfiguration.class})
@WithMockUser
class StockOrderBookControllerTest {
    @Autowired MockMvc mvc;
    @MockBean StockService stockService;
    @Autowired MatchingEngine matchingEngine;

    @Test
    void returnsDepthTenSnapshotForSymbol() throws Exception {
        Stock stock = new Stock("AAPL", "Apple", "NASDAQ", new BigDecimal("10.0000"), true);
        ReflectionTestUtils.setField(stock, "id", 7L);
        when(stockService.getBySymbol("AAPL")).thenReturn(stock);
        matchingEngine.addRestingOrder(7L, new BookOrder(101L, 31L, new BigDecimal("9.5000"), 5, java.time.Instant.parse("2026-01-01T00:00:00Z"), BookSide.BUY));
        matchingEngine.addRestingOrder(7L, new BookOrder(102L, 32L, new BigDecimal("9.5000"), 7, java.time.Instant.parse("2026-01-02T00:00:00Z"), BookSide.BUY));
        matchingEngine.addRestingOrder(7L, new BookOrder(103L, 32L, new BigDecimal("10.0000"), 5, java.time.Instant.parse("2026-01-02T00:00:00Z"), BookSide.SELL));

        mvc.perform(get("/api/v1/stocks/AAPL/orderbook"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.symbol").value("AAPL"))
                .andExpect(jsonPath("$.depth.bids[0].price").value("9.5000"))
                .andExpect(jsonPath("$.depth.bids[0].quantity").value("12"))
                .andExpect(jsonPath("$.depth.asks[0].orderCount").value(1));
    }
}
