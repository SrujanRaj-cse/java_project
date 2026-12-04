package com.example.tradeorder.order;

import jakarta.validation.Valid;
import org.springframework.data.domain.Page;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController @RequestMapping("/api/v1")
public class OrderController {
    private final OrderService service; private final com.example.tradeorder.security.OwnershipGuard access; public OrderController(OrderService service, com.example.tradeorder.security.OwnershipGuard access) { this.service=service; this.access=access; }
    @PostMapping("/accounts/{accountId}/orders") public ResponseEntity<OrderResponse> place(@PathVariable long accountId, @RequestHeader("Idempotency-Key") String key, @Valid @RequestBody PlaceOrderRequest request) {
        access.requireAccount(accountId); OrderPlacement result=service.placeOrder(accountId, key, request); return ResponseEntity.status(result.replayed()?HttpStatus.OK:HttpStatus.CREATED).body(OrderMapper.toResponse(result.order()));
    }
    @GetMapping("/accounts/{accountId}/orders") public Page<OrderResponse> list(@PathVariable long accountId, @RequestParam(required=false) OrderStatus status, @RequestParam(defaultValue="0") int page) { access.requireAccount(accountId); if(page<0) throw new IllegalArgumentException("page must be zero or greater"); return service.listForAccount(accountId,status,page).map(OrderMapper::toResponse); }
    @GetMapping("/orders/{orderId}") public OrderResponse get(@PathVariable long orderId) { var order=service.get(orderId); access.requireAccount(order.getAccount().getId()); return OrderMapper.toResponse(order); }
    @DeleteMapping("/orders/{orderId}") @ResponseStatus(HttpStatus.NO_CONTENT) public void cancel(@PathVariable long orderId) { var order=service.get(orderId); access.requireAccount(order.getAccount().getId()); service.cancelOrder(orderId); }
}
