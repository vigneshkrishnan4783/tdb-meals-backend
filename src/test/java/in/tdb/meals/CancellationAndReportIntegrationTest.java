package in.tdb.meals;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.comparesEqualTo;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.notNullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import in.tdb.meals.config.TimeConfig;
import in.tdb.meals.meal.MealTypeRepository;
import in.tdb.meals.order.MealOrderRepository;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

@SpringBootTest
@AutoConfigureMockMvc
@Import(CancellationAndReportIntegrationTest.MutableClockConfig.class)
class CancellationAndReportIntegrationTest {

    @TestConfiguration
    static class MutableClockConfig {
        static final AtomicReference<Instant> CURRENT_INSTANT =
                new AtomicReference<>(ZonedDateTime.of(2026, 12, 24, 10, 0, 0, 0, TimeConfig.IST).toInstant());

        @Bean
        @Primary
        Clock testClock() {
            return new Clock() {
                @Override
                public ZoneId getZone() {
                    return TimeConfig.IST;
                }

                @Override
                public Clock withZone(ZoneId zone) {
                    return this;
                }

                @Override
                public Instant instant() {
                    return CURRENT_INSTANT.get();
                }
            };
        }
    }

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private MealOrderRepository orderRepository;

    @Autowired
    private MealTypeRepository mealTypeRepository;

    private final LocalDate reportDate = LocalDate.of(2026, 12, 25);

    @BeforeEach
    void setUp() {
        orderRepository.deleteAll();
        mealTypeRepository.deleteAll();
        setIstTime(2026, 12, 25, 9, 0);
    }

    @Test
    void cancelledOrderIsExcludedFromReportAndFreesDailyLimit() throws Exception {
        long thaliId = createMealType("pamba", "Veg Lunch Thali", "60.00", 3);

        long order1 = placeOrder("pamba", reportDate, "Arjun", "9847000001", thaliId, 2);
        placeOrder("pamba", reportDate, "Meera", "9847000002", thaliId, 1);

        // Limit of 3 is now full
        mockMvc.perform(post("/api/v1/centres/pamba/orders")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(orderPayload(reportDate, "Devika", "9847000003", thaliId, 2)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("DAILY_LIMIT_EXCEEDED"));

        // Cancel order1 (quantity 2)
        mockMvc.perform(post("/api/v1/orders/" + order1 + "/cancel"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CANCELLED"))
                .andExpect(jsonPath("$.cancelledAt", notNullValue()));

        // Double cancellation is rejected cleanly
        mockMvc.perform(post("/api/v1/orders/" + order1 + "/cancel"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("ORDER_ALREADY_CANCELLED"));

        // Daily collection report excludes cancelled order1 (only Meera's 1 x 60.00 remains)
        mockMvc.perform(get("/api/v1/centres/pamba/reports/daily-collection")
                        .param("date", reportDate.toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalOrders").value(1))
                .andExpect(jsonPath("$.totalQuantity").value(1))
                .andExpect(jsonPath("$.totalAmount").value(comparesEqualTo(new BigDecimal("60.00")), BigDecimal.class))
                .andExpect(jsonPath("$.mealTypes", hasSize(1)))
                .andExpect(jsonPath("$.mealTypes[0].quantity").value(1));

        // Freed quota of 2 is now available again
        mockMvc.perform(post("/api/v1/centres/pamba/orders")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(orderPayload(reportDate, "Devika", "9847000003", thaliId, 2)))
                .andExpect(status().isCreated());
    }

    @Test
    void orderPlacedAt0015IstIsCountedOnThatIstDateNotPreviousUtcDate() throws Exception {
        long breakfastId = createMealType("pamba", "Breakfast", "40.00", null);

        // 2026-12-24 23:50 IST (= 2026-12-24 18:20 UTC) -> belongs to 2026-12-24 IST
        setIstTime(2026, 12, 24, 23, 50);
        placeOrder("pamba", LocalDate.of(2026, 12, 25), "Late Night Pilgrim", "9847011111", breakfastId, 1);

        // 2026-12-25 00:15 IST (= 2026-12-24 18:45 UTC) -> belongs to 2026-12-25 IST
        setIstTime(2026, 12, 25, 0, 15);
        placeOrder("pamba", LocalDate.of(2026, 12, 25), "Early Morning Pilgrim", "9847022222", breakfastId, 2);

        // 2026-12-24 IST report has only the 23:50 IST order (qty 1, Rs 40.00)
        mockMvc.perform(get("/api/v1/centres/pamba/reports/daily-collection")
                        .param("date", "2026-12-24"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.timezone").value("Asia/Kolkata"))
                .andExpect(jsonPath("$.totalOrders").value(1))
                .andExpect(jsonPath("$.totalQuantity").value(1))
                .andExpect(jsonPath("$.totalAmount").value(comparesEqualTo(new BigDecimal("40.00")), BigDecimal.class));

        // 2026-12-25 IST report has the 00:15 IST order (qty 2, Rs 80.00)
        mockMvc.perform(get("/api/v1/centres/pamba/reports/daily-collection")
                        .param("date", "2026-12-25"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.timezone").value("Asia/Kolkata"))
                .andExpect(jsonPath("$.totalOrders").value(1))
                .andExpect(jsonPath("$.totalQuantity").value(2))
                .andExpect(jsonPath("$.totalAmount").value(comparesEqualTo(new BigDecimal("80.00")), BigDecimal.class));
    }

    @Test
    void reportTotalMatchesSumOfMealTypesTotalsToExactPaisa() throws Exception {
        long breakfastId = createMealType("pamba", "Breakfast", "33.15", null);
        long thaliId = createMealType("pamba", "Veg Lunch Thali", "45.35", null);
        long dinnerId = createMealType("pamba", "Dinner", "19.99", null);

        // Order 1: 2 x 33.15 (66.30) + 3 x 45.35 (136.05) = 202.35
        mockMvc.perform(post("/api/v1/centres/pamba/orders")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "mealDate": "%s",
                                  "pilgrimName": "Pilgrim A",
                                  "pilgrimPhone": "9847033333",
                                  "diningHall": "Hall 1",
                                  "items": [
                                    {"mealTypeId": %d, "quantity": 2},
                                    {"mealTypeId": %d, "quantity": 3}
                                  ]
                                }
                                """.formatted(reportDate, breakfastId, thaliId)))
                .andExpect(status().isCreated());

        // Order 2: 3 x 19.99 (59.97)
        placeOrder("pamba", reportDate, "Pilgrim B", "9847044444", dinnerId, 3);

        MvcResult result = mockMvc.perform(get("/api/v1/centres/pamba/reports/daily-collection")
                        .param("date", reportDate.toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalOrders").value(2))
                .andExpect(jsonPath("$.totalQuantity").value(8))
                .andExpect(jsonPath("$.totalAmount").value(comparesEqualTo(new BigDecimal("262.32")), BigDecimal.class))
                .andExpect(jsonPath("$.mealTypes", hasSize(3)))
                .andReturn();

        JsonNode report = objectMapper.readTree(result.getResponse().getContentAsString());
        BigDecimal reportTotal = report.get("totalAmount").decimalValue();
        BigDecimal sumOfMealTypes = BigDecimal.ZERO;
        for (JsonNode mealType : report.get("mealTypes")) {
            sumOfMealTypes = sumOfMealTypes.add(mealType.get("totalAmount").decimalValue());
        }
        assertThat(reportTotal).isEqualByComparingTo(sumOfMealTypes);
        assertThat(reportTotal).isEqualByComparingTo(new BigDecimal("262.32"));

        // Empty day returns zero cleanly
        mockMvc.perform(get("/api/v1/centres/pamba/reports/daily-collection")
                        .param("date", "2026-12-26"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalOrders").value(0))
                .andExpect(jsonPath("$.totalQuantity").value(0))
                .andExpect(jsonPath("$.totalAmount").value(comparesEqualTo(new BigDecimal("0.00")), BigDecimal.class))
                .andExpect(jsonPath("$.mealTypes", hasSize(0)));
    }

    @Test
    void concurrentCancellationAttemptsAllowOnlyOneSuccess() throws Exception {
        long thaliId = createMealType("pamba", "Veg Lunch Thali", "60.00", 5);
        long orderId = placeOrder("pamba", reportDate, "Arjun", "9847099999", thaliId, 1);

        int threads = 5;
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        CountDownLatch ready = new CountDownLatch(threads);
        CountDownLatch start = new CountDownLatch(1);
        List<Future<Integer>> futures = new ArrayList<>();

        for (int i = 0; i < threads; i++) {
            futures.add(pool.submit(() -> {
                ready.countDown();
                start.await(5, TimeUnit.SECONDS);
                return mockMvc.perform(post("/api/v1/orders/" + orderId + "/cancel"))
                        .andReturn()
                        .getResponse()
                        .getStatus();
            }));
        }

        assertThat(ready.await(5, TimeUnit.SECONDS)).isTrue();
        start.countDown();

        int okCount = 0;
        int conflictCount = 0;
        for (Future<Integer> f : futures) {
            int status = f.get(10, TimeUnit.SECONDS);
            if (status == 200) {
                okCount++;
            } else if (status == 409) {
                conflictCount++;
            } else {
                throw new AssertionError("Unexpected status: " + status);
            }
        }
        pool.shutdownNow();

        assertThat(okCount).isEqualTo(1);
        assertThat(conflictCount).isEqualTo(threads - 1);
    }

    private void setIstTime(int year, int month, int day, int hour, int minute) {
        MutableClockConfig.CURRENT_INSTANT.set(
                ZonedDateTime.of(year, month, day, hour, minute, 0, 0, TimeConfig.IST).toInstant()
        );
    }

    private long createMealType(String centreId, String name, String price, Integer dailyLimit) throws Exception {
        String limitField = dailyLimit == null ? "" : ", \"dailyLimit\": " + dailyLimit;
        MvcResult result = mockMvc.perform(post("/api/v1/centres/" + centreId + "/meal-types")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\": \"" + name + "\", \"price\": " + price + ", \"active\": true" + limitField + "}"))
                .andExpect(status().isCreated())
                .andReturn();
        return objectMapper.readTree(result.getResponse().getContentAsString()).get("id").asLong();
    }

    private long placeOrder(
            String centreId, LocalDate mealDate, String name, String phone, long mealTypeId, int qty)
            throws Exception {
        MvcResult result = mockMvc.perform(post("/api/v1/centres/" + centreId + "/orders")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(orderPayload(mealDate, name, phone, mealTypeId, qty)))
                .andExpect(status().isCreated())
                .andReturn();
        return objectMapper.readTree(result.getResponse().getContentAsString()).get("id").asLong();
    }

    private String orderPayload(LocalDate date, String name, String phone, long mealTypeId, int qty) {
        return """
                {
                  "mealDate": "%s",
                  "pilgrimName": "%s",
                  "pilgrimPhone": "%s",
                  "diningHall": "Main Hall",
                  "items": [{"mealTypeId": %d, "quantity": %d}]
                }
                """.formatted(date, name, phone, mealTypeId, qty);
    }
}
