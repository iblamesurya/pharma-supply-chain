package com.example.order.service;

import com.example.order.dto.CreateOrderRequest;
import com.example.order.entity.Order;
import com.example.order.entity.OrderStatus;
import com.example.order.exception.MedicineNotFoundException;
import com.example.order.exception.MedicineServiceUnavailableException;
import com.example.order.exception.OrderNotFoundException;
import com.example.order.exception.StockUnavailableException;
import com.example.order.repository.OrderRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;

import java.math.BigDecimal;
import java.util.List;

@Service
public class OrderService {

    private static final Logger logger = LoggerFactory.getLogger(OrderService.class);

    private final OrderRepository orderRepository;
    private final RestClient medicineClient;
    private final String internalServiceToken;

    public OrderService(
            OrderRepository orderRepository,
            RestClient medicineClient,
            @Value("${internal.service-token:}") String internalServiceToken
    ) {
        this.orderRepository = orderRepository;
        this.medicineClient = medicineClient;
        this.internalServiceToken = internalServiceToken;
    }

    @Transactional
    public Order create(CreateOrderRequest request, Long authenticatedUserId) {
        MedicineSnapshot medicine = reduceMedicineStock(request.medicineId(), request.quantity());

        Order order = new Order();
        order.setUserId(authenticatedUserId);
        order.setMedicineId(request.medicineId());
        order.setQuantity(request.quantity());
        order.setTotalPrice(medicine.price().multiply(BigDecimal.valueOf(request.quantity())));
        order.setStatus(OrderStatus.CONFIRMED);

        try {
            return orderRepository.save(order);
        } catch (RuntimeException ex) {
            restoreMedicineStockQuietly(request.medicineId(), request.quantity());
            throw ex;
        }
    }

    @Transactional(readOnly = true)
    public List<Order> all() {
        return orderRepository.findAllByOrderByOrderDateDesc();
    }

    @Transactional(readOnly = true)
    public List<Order> byUser(Long userId) {
        return orderRepository.findByUserIdOrderByOrderDateDesc(userId);
    }

    @Transactional(readOnly = true)
    public Order get(Long id) {
        return orderRepository.findById(id)
                .orElseThrow(() -> new OrderNotFoundException("Order not found"));
    }

    @Transactional
    public Order updateStatus(Long id, OrderStatus status) {
        Order order = get(id);
        OrderStatus previous = order.getStatus();
        if (previous == status) {
            return order;
        }

        order.setStatus(status);
        Order saved = orderRepository.save(order);

        if (status == OrderStatus.CANCELLED && previous != OrderStatus.CANCELLED) {
            restoreMedicineStockQuietly(order.getMedicineId(), order.getQuantity());
        }
        return saved;
    }

    @Transactional
    public Order cancel(Long id) {
        Order order = get(id);
        if (order.getStatus() == OrderStatus.CANCELLED) {
            throw new IllegalArgumentException("Order is already cancelled");
        }
        if (order.getStatus() == OrderStatus.SHIPPED || order.getStatus() == OrderStatus.DELIVERED) {
            throw new IllegalArgumentException("Cannot cancel an order that has already been " + order.getStatus().name().toLowerCase());
        }

        order.setStatus(OrderStatus.CANCELLED);
        Order saved = orderRepository.save(order);
        restoreMedicineStockQuietly(order.getMedicineId(), order.getQuantity());
        return saved;
    }

    @Transactional
    public void delete(Long id) {
        Order order = get(id);
        if (order.getStatus() == OrderStatus.PENDING || order.getStatus() == OrderStatus.CONFIRMED) {
            restoreMedicineStockQuietly(order.getMedicineId(), order.getQuantity());
        }
        orderRepository.delete(order);
    }

    private MedicineSnapshot reduceMedicineStock(Long medicineId, int quantity) {
        MedicineSnapshot medicine;
        try {
            medicine = medicineClient.post()
                    .uri(uriBuilder -> uriBuilder
                            .path("/medicines/{id}/stock/reduce")
                            .queryParam("quantity", quantity)
                            .build(medicineId))
                    .header("X-Internal-Service-Token", internalServiceToken)
                    .retrieve()
                    .body(MedicineSnapshot.class);
        } catch (RestClientResponseException exception) {
            if (exception.getStatusCode().value() == 404) {
                throw new MedicineNotFoundException("Medicine not found");
            }
            if (exception.getStatusCode().value() == 409) {
                throw new StockUnavailableException("Insufficient stock");
            }
            throw new MedicineServiceUnavailableException("Medicine service rejected the order");
        } catch (RestClientException exception) {
            throw new MedicineServiceUnavailableException("Medicine service is unavailable");
        }

        if (medicine == null || medicine.price() == null) {
            throw new StockUnavailableException("Medicine service returned no medicine");
        }
        return medicine;
    }

    private void restoreMedicineStockQuietly(Long medicineId, int quantity) {
        try {
            medicineClient.post()
                    .uri(uriBuilder -> uriBuilder
                            .path("/medicines/{id}/stock/restore")
                            .queryParam("quantity", quantity)
                            .build(medicineId))
                    .header("X-Internal-Service-Token", internalServiceToken)
                    .retrieve()
                    .toBodilessEntity();
        } catch (RuntimeException ex) {
            logger.warn("Failed to restore stock for medicine {} (quantity {}): {}", medicineId, quantity, ex.getMessage());
        }
    }

    public record MedicineSnapshot(Long id, BigDecimal price, int stock) {
    }
}
