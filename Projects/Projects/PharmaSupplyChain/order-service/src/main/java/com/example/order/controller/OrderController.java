package com.example.order.controller;

import com.example.order.dto.CreateOrderRequest;
import com.example.order.dto.UpdateStatusRequest;
import com.example.order.entity.Order;
import com.example.order.security.JwtPrincipal;
import com.example.order.service.OrderService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/orders")
public class OrderController {

    private final OrderService orderService;

    public OrderController(OrderService orderService) {
        this.orderService = orderService;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public Order create(@Valid @RequestBody CreateOrderRequest request, Authentication authentication) {
        JwtPrincipal principal = principal(authentication);
        Long targetUserId = isAdmin(principal) && request.userId() != null
                ? request.userId()
                : principal.userId();
        return orderService.create(request, targetUserId);
    }

    @GetMapping
    public List<Order> all(Authentication authentication) {
        if (!isAdmin(principal(authentication))) {
            throw new AccessDeniedException("Only administrators can view all orders");
        }
        return orderService.all();
    }

    @GetMapping("/my")
    public List<Order> myOrders(Authentication authentication) {
        return orderService.byUser(principal(authentication).userId());
    }

    @GetMapping("/{id}")
    public Order get(@PathVariable Long id, Authentication authentication) {
        Order order = orderService.get(id);
        assertOwnerOrAdmin(order, principal(authentication));
        return order;
    }

    @GetMapping("/user/{userId}")
    public List<Order> byUser(@PathVariable Long userId, Authentication authentication) {
        JwtPrincipal principal = principal(authentication);
        if (!isAdmin(principal) && !principal.userId().equals(userId)) {
            throw new AccessDeniedException("Cannot view another user's orders");
        }
        return orderService.byUser(userId);
    }

    @PutMapping("/{id}/status")
    public Order updateStatus(@PathVariable Long id, @Valid @RequestBody UpdateStatusRequest request) {
        return orderService.updateStatus(id, request.status());
    }

    @PutMapping("/{id}/cancel")
    public Order cancelPut(@PathVariable Long id, Authentication authentication) {
        return cancelOrder(id, authentication);
    }

    @PostMapping("/{id}/cancel")
    public Order cancelPost(@PathVariable Long id, Authentication authentication) {
        return cancelOrder(id, authentication);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable Long id) {
        orderService.delete(id);
    }

    private Order cancelOrder(Long id, Authentication authentication) {
        Order order = orderService.get(id);
        assertOwnerOrAdmin(order, principal(authentication));
        return orderService.cancel(id);
    }

    private JwtPrincipal principal(Authentication authentication) {
        if (authentication == null || !(authentication.getPrincipal() instanceof JwtPrincipal jwtPrincipal)) {
            throw new AccessDeniedException("Authentication required");
        }
        return jwtPrincipal;
    }

    private boolean isAdmin(JwtPrincipal principal) {
        return "ADMIN".equals(principal.role());
    }

    private void assertOwnerOrAdmin(Order order, JwtPrincipal principal) {
        if (!isAdmin(principal) && !principal.userId().equals(order.getUserId())) {
            throw new AccessDeniedException("Cannot access another user's order");
        }
    }
}
