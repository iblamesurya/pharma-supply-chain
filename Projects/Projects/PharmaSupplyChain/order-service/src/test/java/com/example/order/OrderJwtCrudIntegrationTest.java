package com.example.order;

import com.example.order.repository.OrderRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpServer;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import jakarta.servlet.Filter;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import javax.crypto.SecretKey;
import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Date;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
class OrderJwtCrudIntegrationTest {

    private static HttpServer mockMedicineServer;
    private static final AtomicInteger reduceCalls = new AtomicInteger();
    private static final AtomicInteger restoreCalls = new AtomicInteger();

    @DynamicPropertySource
    static void registerMedicineServer(DynamicPropertyRegistry registry) throws IOException {
        mockMedicineServer = HttpServer.create(new InetSocketAddress(0), 0);
        mockMedicineServer.createContext("/medicines/10/stock/reduce", exchange -> {
            reduceCalls.incrementAndGet();
            byte[] body = "{\"id\":10,\"price\":12.50,\"stock\":18}".getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, body.length);
            try (OutputStream os = exchange.getResponseBody()) {
                os.write(body);
            }
        });
        mockMedicineServer.createContext("/medicines/10/stock/restore", exchange -> {
            restoreCalls.incrementAndGet();
            byte[] body = "{\"id\":10,\"price\":12.50,\"stock\":20}".getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, body.length);
            try (OutputStream os = exchange.getResponseBody()) {
                os.write(body);
            }
        });
        mockMedicineServer.start();
        registry.add("medicine-service.url", () -> "http://localhost:" + mockMedicineServer.getAddress().getPort());
    }

    @AfterAll
    static void stopMedicineServer() {
        if (mockMedicineServer != null) {
            mockMedicineServer.stop(0);
        }
    }

    @Autowired
    private WebApplicationContext context;

    @Autowired
    private Filter springSecurityFilterChain;

    @Autowired
    private OrderRepository orderRepository;

    @Value("${jwt.secret}")
    private String jwtSecret;

    private final ObjectMapper objectMapper = new ObjectMapper();
    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(context)
                .addFilters(springSecurityFilterChain)
                .build();
        orderRepository.deleteAll();
        reduceCalls.set(0);
        restoreCalls.set(0);
    }

    @Test
    void customerAndAdminOrderCrudWithJwtAndOwnershipChecks() throws Exception {
        String customer1Token = createJwt(101, "user1@example.com", "CUSTOMER");
        String customer2Token = createJwt(102, "user2@example.com", "CUSTOMER");
        String adminToken = createJwt(1, "admin@example.com", "ADMIN");

        // 1. Unauthenticated create fails with 401
        mockMvc.perform(post("/orders")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "medicineId": 10,
                                  "quantity": 2
                                }
                                """))
                .andExpect(status().isUnauthorized());

        // 2. Customer creates order using JWT userId (no userId needed in body)
        MvcResult createResult = mockMvc.perform(post("/orders")
                        .header("Authorization", "Bearer " + customer1Token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "medicineId": 10,
                                  "quantity": 2
                                }
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.userId").value(101))
                .andExpect(jsonPath("$.totalPrice").value(25.00))
                .andExpect(jsonPath("$.status").value("CONFIRMED"))
                .andReturn();

        Long orderId = objectMapper.readTree(createResult.getResponse().getContentAsString()).get("id").asLong();
        assertEquals(1, reduceCalls.get());

        // 3. Owner reads own orders via /orders/my and /orders/{id}
        mockMvc.perform(get("/orders/my")
                        .header("Authorization", "Bearer " + customer1Token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value(orderId));

        mockMvc.perform(get("/orders/" + orderId)
                        .header("Authorization", "Bearer " + customer1Token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(orderId));

        // 4. Another customer is forbidden from reading or cancelling
        mockMvc.perform(get("/orders/" + orderId)
                        .header("Authorization", "Bearer " + customer2Token))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/orders")
                        .header("Authorization", "Bearer " + customer1Token))
                .andExpect(status().isForbidden());

        // 5. Admin lists all orders and updates order status
        mockMvc.perform(get("/orders")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value(orderId));

        mockMvc.perform(put("/orders/" + orderId + "/status")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "status": "PROCESSING"
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("PROCESSING"));

        // 6. Owner cancels confirmed/pending order (or admin cancels) -> restores stock
        MvcResult secondOrder = mockMvc.perform(post("/orders")
                        .header("Authorization", "Bearer " + customer1Token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "medicineId": 10,
                                  "quantity": 1
                                }
                                """))
                .andExpect(status().isCreated())
                .andReturn();

        Long secondOrderId = objectMapper.readTree(secondOrder.getResponse().getContentAsString()).get("id").asLong();

        mockMvc.perform(put("/orders/" + secondOrderId + "/cancel")
                        .header("Authorization", "Bearer " + customer1Token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CANCELLED"));

        assertEquals(1, restoreCalls.get());

        // 7. Admin deletes order
        mockMvc.perform(delete("/orders/" + orderId)
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isNoContent());

        assertFalse(orderRepository.existsById(orderId));
    }

    private String createJwt(int userId, String email, String role) {
        SecretKey key = Keys.hmacShaKeyFor(jwtSecret.getBytes(StandardCharsets.UTF_8));
        Instant now = Instant.now();
        return Jwts.builder()
                .subject(email)
                .claim("userId", userId)
                .claim("role", role)
                .issuedAt(Date.from(now))
                .expiration(Date.from(now.plus(1, ChronoUnit.HOURS)))
                .signWith(key)
                .compact();
    }
}
