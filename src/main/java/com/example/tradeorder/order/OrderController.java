package com.example.tradeorder.order;

import jakarta.validation.Valid;
import org.springframework.data.domain.Page;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController @RequestMapping("/api/v1")
public class OrderController {
    private final OrderService service; public OrderController(OrderService service) { this.service=service; }
    @PostMapping("/accounts/{accountId}/orders") public ResponseEntity<OrderResponse> place(@PathVariable long accountId, @RequestHeader("Idempotency-Key") String key, @Valid @RequestBody PlaceOrderRequest request) {
        OrderPlacement result=service.placeOrder(accountId, key, request); return ResponseEntity.status(result.replayed()?HttpStatus.OK:HttpStatus.CREATED).body(OrderMapper.toResponse(result.order()));
    }
    @GetMapping("/accounts/{accountId}/orders") public Page<OrderResponse> list(@PathVariable long accountId, @RequestParam(required=false) OrderStatus status, @RequestParam(defaultValue="0") int page) { if(page<0) throw new IllegalArgumentException("page must be zero or greater"); return service.listForAccount(accountId,status,page).map(OrderMapper::toResponse); }
    @GetMapping("/orders/{orderId}") public OrderResponse get(@PathVariable long orderId) { return OrderMapper.toResponse(service.get(orderId)); }
    @DeleteMapping("/orders/{orderId}") @ResponseStatus(HttpStatus.NO_CONTENT) public void cancel(@PathVariable long orderId) { service.cancelOrder(orderId); }
}
