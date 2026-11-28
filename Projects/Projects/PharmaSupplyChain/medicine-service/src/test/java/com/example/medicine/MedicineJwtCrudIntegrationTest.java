package com.example.medicine;

import com.example.medicine.repository.MedicineRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import jakarta.servlet.Filter;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Date;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
class MedicineJwtCrudIntegrationTest {

    @Autowired
    private WebApplicationContext context;

    @Autowired
    private Filter springSecurityFilterChain;

    @Autowired
    private MedicineRepository medicineRepository;

    @Value("${jwt.secret}")
    private String jwtSecret;

    @Value("${internal.service-token}")
    private String internalServiceToken;

    private final ObjectMapper objectMapper = new ObjectMapper();
    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(context)
                .addFilters(springSecurityFilterChain)
                .build();
        medicineRepository.deleteAll();
    }

    @Test
    void adminJwtCanPerformMedicineCrudAndInternalTokenManagesStock() throws Exception {
        // Small userId values serialize as JSON Integer; verify JWT filter handles Number claims properly.
        String adminToken = createJwt(1, "admin@example.com", "ADMIN");
        String customerToken = createJwt(2, "customer@example.com", "CUSTOMER");

        // 1. Unauthenticated and customer writes are rejected
        mockMvc.perform(post("/medicines")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(medicineJson("Paracetamol 500mg", 12.50, 20)))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(post("/medicines")
                        .header("Authorization", "Bearer " + customerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(medicineJson("Paracetamol 500mg", 12.50, 20)))
                .andExpect(status().isForbidden());

        // 2. Admin creates medicine
        MvcResult createResult = mockMvc.perform(post("/medicines")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(medicineJson("Paracetamol 500mg", 12.50, 20)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.name").value("Paracetamol 500mg"))
                .andExpect(jsonPath("$.stock").value(20))
                .andReturn();

        Long medicineId = objectMapper.readTree(createResult.getResponse().getContentAsString()).get("id").asLong();

        // 3. Public catalog read and search
        mockMvc.perform(get("/medicines")
                        .queryParam("search", "para")
                        .queryParam("category", "Pain Relief"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value(medicineId));

        mockMvc.perform(get("/medicines/" + medicineId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Paracetamol 500mg"));

        // 4. Admin updates medicine
        mockMvc.perform(put("/medicines/" + medicineId)
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(medicineJson("Paracetamol Extra", 15.00, 10)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Paracetamol Extra"))
                .andExpect(jsonPath("$.stock").value(10));

        // 5. Stock reduction and restoration require internal service token (not admin JWT)
        mockMvc.perform(post("/medicines/" + medicineId + "/stock/reduce?quantity=3")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/medicines/" + medicineId + "/stock/reduce?quantity=3")
                        .header("X-Internal-Service-Token", internalServiceToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.stock").value(7));

        mockMvc.perform(post("/medicines/" + medicineId + "/stock/restore?quantity=2")
                        .header("X-Internal-Service-Token", internalServiceToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.stock").value(9));

        // 6. Admin deletes medicine
        mockMvc.perform(delete("/medicines/" + medicineId)
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isNoContent());

        assertFalse(medicineRepository.existsById(medicineId));
    }

    private String medicineJson(String name, double price, int stock) {
        return """
                {
                  "name": "%s",
                  "description": "Effective relief",
                  "category": "Pain Relief",
                  "price": %s,
                  "stock": %d,
                  "prescriptionRequired": false,
                  "manufacturer": "HealCorp"
                }
                """.formatted(name, price, stock);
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
