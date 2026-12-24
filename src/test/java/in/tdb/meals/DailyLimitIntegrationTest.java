package in.tdb.meals;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.ObjectMapper;
import in.tdb.meals.config.TimeConfig;
import in.tdb.meals.meal.MealTypeRepository;
import in.tdb.meals.order.MealOrderRepository;
import in.tdb.meals.order.OrderItemRepository;
import in.tdb.meals.order.OrderStatus;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

@SpringBootTest
@AutoConfigureMockMvc
class DailyLimitIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private MealOrderRepository orderRepository;

    @Autowired
    private OrderItemRepository orderItemRepository;

    @Autowired
    private MealTypeRepository mealTypeRepository;

    private LocalDate tomorrow;

    @BeforeEach
    void setUp() {
        orderRepository.deleteAll();
        mealTypeRepository.deleteAll();
        tomorrow = LocalDate.now(TimeConfig.IST).plusDays(1);
    }

    @Test
    void withDailyLimit5And4OrderedOrderFor2IsRejectedAndOrderFor1Succeeds() throws Exception {
        long thaliId = createMealType("pamba", "Veg Lunch Thali", "60.00", 5);

        // Order 4 first
        mockMvc.perform(post("/api/v1/centres/pamba/orders")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(orderPayload(tomorrow, "Pilgrim 1", "9847000001", thaliId, 4)))
                .andExpect(status().isCreated());

        // Order 2 -> exceeds daily limit of 5
        mockMvc.perform(post("/api/v1/centres/pamba/orders")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(orderPayload(tomorrow, "Pilgrim 2", "9847000002", thaliId, 2)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("DAILY_LIMIT_EXCEEDED"));

        // Order 1 -> reaches exact limit of 5
        mockMvc.perform(post("/api/v1/centres/pamba/orders")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(orderPayload(tomorrow, "Pilgrim 3", "9847000003", thaliId, 1)))
                .andExpect(status().isCreated());

        // Different date still has full quota of 5
        mockMvc.perform(post("/api/v1/centres/pamba/orders")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(orderPayload(tomorrow.plusDays(1), "Pilgrim 4", "9847000004", thaliId, 5)))
                .andExpect(status().isCreated());
    }

    @Test
    void twentySimultaneousOrdersAgainstDailyLimitOfFiveAllowExactlyFive() throws Exception {
        long thaliId = createMealType("pamba", "Veg Lunch Thali", "60.00", 5);

        int threads = 20;
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        CountDownLatch ready = new CountDownLatch(threads);
        CountDownLatch start = new CountDownLatch(1);

        List<Future<Integer>> futures = new ArrayList<>();
        for (int i = 0; i < threads; i++) {
            final int index = i;
            Callable<Integer> task = () -> {
                ready.countDown();
                start.await(5, TimeUnit.SECONDS);
                MvcResult result = mockMvc.perform(post("/api/v1/centres/pamba/orders")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(orderPayload(
                                        tomorrow,
                                        "Pilgrim " + index,
                                        "98471000" + String.format("%02d", index),
                                        thaliId,
                                        1)))
                        .andReturn();
                return result.getResponse().getStatus();
            };
            futures.add(pool.submit(task));
        }

        assertThat(ready.await(5, TimeUnit.SECONDS)).isTrue();
        start.countDown();

        int createdCount = 0;
        int conflictCount = 0;
        for (Future<Integer> future : futures) {
            int statusCode = future.get(15, TimeUnit.SECONDS);
            if (statusCode == 201) {
                createdCount++;
            } else if (statusCode == 409) {
                conflictCount++;
            } else {
                throw new AssertionError("Unexpected HTTP status: " + statusCode);
            }
        }
        pool.shutdownNow();

        assertThat(createdCount).isEqualTo(5);
        assertThat(conflictCount).isEqualTo(15);
        long booked = orderItemRepository.sumQuantityByMealTypeAndDateAndStatus(
                thaliId, tomorrow, OrderStatus.CONFIRMED);
        assertThat(booked).isEqualTo(5L);
    }

    @Test
    void failedMultiItemOrderRollsBackAtomicallyAndDoesNotConsumeFirstMealQuota() throws Exception {
        long breakfastId = createMealType("pamba", "Breakfast", "40.00", 2);
        long thaliId = createMealType("pamba", "Veg Lunch Thali", "60.00", 1);

        // Request 2 Breakfast (ok) + 2 Thali (exceeds limit 1) -> entire order rejected
        mockMvc.perform(post("/api/v1/centres/pamba/orders")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "mealDate": "%s",
                                  "pilgrimName": "Suresh",
                                  "pilgrimPhone": "9847055555",
                                  "diningHall": "Hall 1",
                                  "items": [
                                    {"mealTypeId": %d, "quantity": 2},
                                    {"mealTypeId": %d, "quantity": 2}
                                  ]
                                }
                                """.formatted(tomorrow, breakfastId, thaliId)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("DAILY_LIMIT_EXCEEDED"));

        // Breakfast quota of 2 is still completely untouched
        mockMvc.perform(post("/api/v1/centres/pamba/orders")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(orderPayload(tomorrow, "Lakshmi", "9847066666", breakfastId, 2)))
                .andExpect(status().isCreated());
    }

    @Test
    void mealTypeWithoutDailyLimitIsUnlimitedAndCanBeUpdatedOrCleared() throws Exception {
        long dinnerId = createMealType("pamba", "Dinner", "50.00", null);

        mockMvc.perform(post("/api/v1/centres/pamba/orders")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(orderPayload(tomorrow, "Pilgrim", "9847077777", dinnerId, 50)))
                .andExpect(status().isCreated());

        // Set limit to 50 -> next order of 1 is rejected
        mockMvc.perform(patch("/api/v1/centres/pamba/meal-types/" + dinnerId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"dailyLimit\": 50}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.dailyLimit").value(50));

        mockMvc.perform(post("/api/v1/centres/pamba/orders")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(orderPayload(tomorrow, "Pilgrim 2", "9847088888", dinnerId, 1)))
                .andExpect(status().isConflict());

        // Clear daily limit -> order succeeds again
        mockMvc.perform(patch("/api/v1/centres/pamba/meal-types/" + dinnerId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"clearDailyLimit\": true}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.dailyLimit").doesNotExist());

        mockMvc.perform(post("/api/v1/centres/pamba/orders")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(orderPayload(tomorrow, "Pilgrim 2", "9847088888", dinnerId, 1)))
                .andExpect(status().isCreated());
    }

    @Test
    void concurrentReverseOrderedMultiItemRequestsDoNotDeadlock() throws Exception {
        long breakfastId = createMealType("pamba", "Breakfast", "40.00", 6);
        long thaliId = createMealType("pamba", "Veg Lunch Thali", "60.00", 6);

        int threads = 12;
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        CountDownLatch ready = new CountDownLatch(threads);
        CountDownLatch start = new CountDownLatch(1);

        List<Future<Integer>> futures = new ArrayList<>();
        for (int i = 0; i < threads; i++) {
            final int index = i;
            final long firstId = (index % 2 == 0) ? breakfastId : thaliId;
            final long secondId = (index % 2 == 0) ? thaliId : breakfastId;
            futures.add(pool.submit(() -> {
                ready.countDown();
                start.await(5, TimeUnit.SECONDS);
                String body = """
                        {
                          "mealDate": "%s",
                          "pilgrimName": "Pilgrim %d",
                          "pilgrimPhone": "98472000%02d",
                          "diningHall": "Main Hall",
                          "items": [
                            {"mealTypeId": %d, "quantity": 1},
                            {"mealTypeId": %d, "quantity": 1}
                          ]
                        }
                        """.formatted(tomorrow, index, index, firstId, secondId);
                return mockMvc.perform(post("/api/v1/centres/pamba/orders")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(body))
                        .andReturn()
                        .getResponse()
                        .getStatus();
            }));
        }

        assertThat(ready.await(5, TimeUnit.SECONDS)).isTrue();
        start.countDown();

        int created = 0;
        int conflicts = 0;
        for (Future<Integer> future : futures) {
            int code = future.get(15, TimeUnit.SECONDS);
            if (code == 201) {
                created++;
            } else if (code == 409) {
                conflicts++;
            } else {
                throw new AssertionError("Unexpected HTTP status: " + code);
            }
        }
        pool.shutdownNow();

        assertThat(created).isEqualTo(6);
        assertThat(conflicts).isEqualTo(6);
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
