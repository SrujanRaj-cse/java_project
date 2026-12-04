package com.example.tradeorder.api;

import com.example.tradeorder.common.CorrelationIdFilter;
import com.example.tradeorder.common.GlobalExceptionHandler;
import com.example.tradeorder.common.ResourceNotFoundException;
import com.example.tradeorder.order.InactiveStockException;
import com.example.tradeorder.order.InsufficientFundsException;
import com.example.tradeorder.order.InsufficientSharesException;
import com.example.tradeorder.order.Order;
import com.example.tradeorder.order.OrderController;
import com.example.tradeorder.order.OrderNotCancellableException;
import com.example.tradeorder.order.OrderPlacement;
import com.example.tradeorder.order.OrderService;
import com.example.tradeorder.order.OrderStatus;
import com.example.tradeorder.order.PlaceOrderRequest;
import com.example.tradeorder.order.Side;
import com.example.tradeorder.account.Account;
import com.example.tradeorder.stock.Stock;
import com.example.tradeorder.user.User;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.security.test.context.support.WithMockUser;
import com.example.tradeorder.security.SecurityConfiguration;
import com.example.tradeorder.security.OwnershipGuard;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Optional;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.doReturn;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(OrderController.class)
@Import({GlobalExceptionHandler.class, CorrelationIdFilter.class, SecurityConfiguration.class})
@WithMockUser(username="7")
class OrderControllerTest {
    @Autowired MockMvc mvc;
    @MockBean OrderService service;
    @MockBean OwnershipGuard ownershipGuard;

    private Order order(OrderStatus state) {
        User user = new User("test@example.com", "Test", Instant.now());
        Account account = new Account(user, new BigDecimal("100.0000"), BigDecimal.ZERO.setScale(4), "USD", Instant.now());
        ReflectionTestUtils.setField(account, "id", 7L);
        Stock stock = new Stock("AAPL", "Apple", "NASDAQ", new BigDecimal("10.0000"), true);
        return new Order(account, stock, Side.BUY, new BigDecimal("10.0000"), 2, 0, state, "key", Instant.now(), Instant.now());
    }

    @Test void newOrderReturns201AndDto() throws Exception {
        when(service.placeOrder(eq(7L), eq("key-1"), any(PlaceOrderRequest.class))).thenReturn(new OrderPlacement(order(OrderStatus.NEW), false));
        mvc.perform(post("/api/v1/accounts/7/orders").header("Idempotency-Key", "key-1")
                        .contentType(MediaType.APPLICATION_JSON).content("""
                                {"symbol":"AAPL","side":"BUY","price":"10.0000","quantity":"2"}
                                """))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.status").value("NEW"))
                .andExpect(jsonPath("$.symbol").value("AAPL"))
                .andExpect(jsonPath("$.price").value("10.0000"))
                .andExpect(jsonPath("$.quantity").value("2"));
    }

    @Test void replayReturns200() throws Exception {
        when(service.placeOrder(eq(7L), eq("key-1"), any(PlaceOrderRequest.class))).thenReturn(new OrderPlacement(order(OrderStatus.NEW), true));
        mvc.perform(post("/api/v1/accounts/7/orders").header("Idempotency-Key", "key-1")
                        .contentType(MediaType.APPLICATION_JSON).content("""
                                {"symbol":"AAPL","side":"BUY","price":"10.0000","quantity":"2"}
                                """))
                .andExpect(status().isOk());
    }

    @Test void missingIdempotencyHeaderHasConsistent400Body() throws Exception {
        mvc.perform(post("/api/v1/accounts/7/orders").contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"symbol":"AAPL","side":"BUY","price":10,"quantity":2}
                                """))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.timestamp").exists())
                .andExpect(jsonPath("$.status").value(400)).andExpect(jsonPath("$.path").value("/api/v1/accounts/7/orders"))
                .andExpect(jsonPath("$.correlationId").exists());
    }

    @Test void rejectsTooPrecisePriceAndFractionalOrZeroQuantity() throws Exception {
        mvc.perform(post("/api/v1/accounts/7/orders").header("Idempotency-Key", "key")
                        .contentType(MediaType.APPLICATION_JSON).content("""
                                {"symbol":"AAPL","side":"BUY","price":1.00001,"quantity":1}
                                """))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.status").value(400));
        mvc.perform(post("/api/v1/accounts/7/orders").header("Idempotency-Key", "key")
                        .contentType(MediaType.APPLICATION_JSON).content("""
                                {"symbol":"AAPL","side":"BUY","price":1,"quantity":1.5}
                                """))
                .andExpect(status().isBadRequest());
        mvc.perform(post("/api/v1/accounts/7/orders").header("Idempotency-Key", "key")
                        .contentType(MediaType.APPLICATION_JSON).content("""
                                {"symbol":"AAPL","side":"BUY","price":1,"quantity":0}
                                """))
                .andExpect(status().isBadRequest());
    }

    @Test void mapsBusinessErrorsTo409() throws Exception {
        when(service.placeOrder(eq(7L), eq("key"), any(PlaceOrderRequest.class))).thenThrow(new InsufficientFundsException("cash"));
        mvc.perform(post("/api/v1/accounts/7/orders").header("Idempotency-Key", "key").contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"symbol":"AAPL","side":"BUY","price":1,"quantity":1}
                                """))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.error").value("Conflict"));
    }

    @Test void mapsNotFoundAndNotCancellable() throws Exception {
        when(service.get(99L)).thenThrow(new ResourceNotFoundException("missing"));
        mvc.perform(get("/api/v1/orders/99")).andExpect(status().isNotFound()).andExpect(jsonPath("$.status").value(404));
        doReturn(order(OrderStatus.FILLED)).when(service).get(99L);
        when(service.cancelOrder(99L)).thenThrow(new OrderNotCancellableException("filled"));
        mvc.perform(delete("/api/v1/orders/99")).andExpect(status().isConflict()).andExpect(jsonPath("$.path").value("/api/v1/orders/99"));
    }

    @Test void mapsInactiveStockAndInsufficientSharesTo409() throws Exception {
        String body = """
                {"symbol":"AAPL","side":"SELL","price":1,"quantity":1}
                """;
        when(service.placeOrder(eq(7L), eq("key"), any(PlaceOrderRequest.class))).thenThrow(new InactiveStockException("inactive"));
        mvc.perform(post("/api/v1/accounts/7/orders").header("Idempotency-Key", "key").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isConflict());
        when(service.placeOrder(eq(7L), eq("shares"), any(PlaceOrderRequest.class))).thenThrow(new InsufficientSharesException("shares"));
        mvc.perform(post("/api/v1/accounts/7/orders").header("Idempotency-Key", "shares").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.correlationId").exists());
    }

    @Test void rejectsBlankIdempotencyKeyAndNegativePage() throws Exception {
        when(service.placeOrder(eq(7L), eq(" "), any(PlaceOrderRequest.class))).thenThrow(new IllegalArgumentException("Idempotency-Key is blank"));
        mvc.perform(post("/api/v1/accounts/7/orders").header("Idempotency-Key", " ").contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"symbol":"AAPL","side":"BUY","price":1,"quantity":1}
                                """))
                .andExpect(status().isBadRequest());
        mvc.perform(get("/api/v1/accounts/7/orders?page=-1")).andExpect(status().isBadRequest());
    }


    @Test void databaseIdempotencyUniqueViolationIsConflictNotServerError() throws Exception {
        when(service.placeOrder(eq(7L), eq("raced-key"), any(PlaceOrderRequest.class)))
                .thenThrow(new DataIntegrityViolationException("uq_orders_account_idempotency_key"));
        mvc.perform(post("/api/v1/accounts/7/orders").header("Idempotency-Key", "raced-key")
                        .contentType(MediaType.APPLICATION_JSON).content("""
                                {"symbol":"AAPL","side":"BUY","price":1,"quantity":1}
                                """))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.status").value(409));
    }

}
