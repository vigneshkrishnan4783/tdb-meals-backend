package in.tdb.meals;

import static org.hamcrest.Matchers.comparesEqualTo;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.notNullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import in.tdb.meals.config.TimeConfig;
import in.tdb.meals.meal.MealTypeRepository;
import in.tdb.meals.order.MealOrderRepository;
import java.math.BigDecimal;
import java.time.LocalDate;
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
class MealsAndOrdersIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private MealOrderRepository orderRepository;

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
    void orderForTwoVegLunchThaliAndOneBreakfastCalculatesTotal160AndCanBeFetchedById() throws Exception {
        long thaliId = createMealType("pamba", "Veg Lunch Thali", "60.00", true);
        long breakfastId = createMealType("pamba", "Breakfast", "40.00", true);

        String orderBody = """
                {
                  "mealDate": "%s",
                  "pilgrimName": "Arjun Nair",
                  "pilgrimPhone": "98470 12345",
                  "diningHall": "Annadanam Hall 1",
                  "items": [
                    {"mealTypeId": %d, "quantity": 2},
                    {"mealTypeId": %d, "quantity": 1}
                  ]
                }
                """.formatted(tomorrow, thaliId, breakfastId);

        MvcResult createResult = mockMvc.perform(post("/api/v1/centres/pamba/orders")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(orderBody))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id", notNullValue()))
                .andExpect(jsonPath("$.centreId").value("pamba"))
                .andExpect(jsonPath("$.pilgrimName").value("Arjun Nair"))
                .andExpect(jsonPath("$.pilgrimPhone").value("9847012345"))
                .andExpect(jsonPath("$.diningHall").value("Annadanam Hall 1"))
                .andExpect(jsonPath("$.status").value("CONFIRMED"))
                .andExpect(jsonPath("$.totalAmount").value(comparesEqualTo(new BigDecimal("160.00")), BigDecimal.class))
                .andExpect(jsonPath("$.items", hasSize(2)))
                .andExpect(jsonPath("$.items[0].lineTotal").value(comparesEqualTo(new BigDecimal("120.00")), BigDecimal.class))
                .andExpect(jsonPath("$.items[1].lineTotal").value(comparesEqualTo(new BigDecimal("40.00")), BigDecimal.class))
                .andReturn();

        long orderId = objectMapper.readTree(createResult.getResponse().getContentAsString()).get("id").asLong();

        // Update meal price later and confirm historical order total stays unchanged
        mockMvc.perform(patch("/api/v1/centres/pamba/meal-types/" + thaliId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"price\": 75.00}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.price").value(comparesEqualTo(new BigDecimal("75.00")), BigDecimal.class));

        mockMvc.perform(get("/api/v1/orders/" + orderId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(orderId))
                .andExpect(jsonPath("$.totalAmount").value(comparesEqualTo(new BigDecimal("160.00")), BigDecimal.class))
                .andExpect(jsonPath("$.items", hasSize(2)));
    }

    @Test
    void orderForInactiveMealTypeIsRejectedWithConsistentErrorFormat() throws Exception {
        long dinnerId = createMealType("pamba", "Dinner", "50.00", true);

        mockMvc.perform(patch("/api/v1/centres/pamba/meal-types/" + dinnerId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"active\": false}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.active").value(false));

        String orderBody = """
                {
                  "mealDate": "%s",
                  "pilgrimName": "Meera Pillai",
                  "pilgrimPhone": "9847099999",
                  "diningHall": "Guest House Hall",
                  "items": [
                    {"mealTypeId": %d, "quantity": 1}
                  ]
                }
                """.formatted(tomorrow, dinnerId);

        mockMvc.perform(post("/api/v1/centres/pamba/orders")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(orderBody))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.timestamp", notNullValue()))
                .andExpect(jsonPath("$.status").value(409))
                .andExpect(jsonPath("$.code").value("INACTIVE_MEAL_TYPE"))
                .andExpect(jsonPath("$.message", notNullValue()))
                .andExpect(jsonPath("$.path").value("/api/v1/centres/pamba/orders"))
                .andExpect(jsonPath("$.details", hasSize(0)));
    }

    @Test
    void invalidInputsAndNotFoundReturnConsistentJsonErrorFormat() throws Exception {
        // Validation error: blank pilgrim name, empty items
        mockMvc.perform(post("/api/v1/centres/pamba/orders")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "mealDate": "%s",
                                  "pilgrimName": " ",
                                  "pilgrimPhone": "abc",
                                  "diningHall": "",
                                  "items": []
                                }
                                """.formatted(tomorrow)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.path").value("/api/v1/centres/pamba/orders"))
                .andExpect(jsonPath("$.details").isArray());

        // Malformed JSON
        mockMvc.perform(post("/api/v1/centres/pamba/orders")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{invalid-json"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.code").value("MALFORMED_REQUEST"));

        // Non-existent order
        mockMvc.perform(get("/api/v1/orders/999999"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404))
                .andExpect(jsonPath("$.code").value("ORDER_NOT_FOUND"))
                .andExpect(jsonPath("$.path").value("/api/v1/orders/999999"));
    }

    @Test
    void mealTypeFromAnotherCentreIsRejected() throws Exception {
        long nilakkalMealId = createMealType("nilakkal", "Breakfast", "40.00", true);

        mockMvc.perform(post("/api/v1/centres/pamba/orders")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "mealDate": "%s",
                                  "pilgrimName": "Devika",
                                  "pilgrimPhone": "9847011111",
                                  "diningHall": "Hall A",
                                  "items": [{"mealTypeId": %d, "quantity": 1}]
                                }
                                """.formatted(tomorrow, nilakkalMealId)))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("MEAL_TYPE_NOT_FOUND"));
    }

    @Test
    void duplicateMealTypeInSameOrderIsRejected() throws Exception {
        long thaliId = createMealType("pamba", "Veg Lunch Thali", "60.00", true);

        mockMvc.perform(post("/api/v1/centres/pamba/orders")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "mealDate": "%s",
                                  "pilgrimName": "Kiran",
                                  "pilgrimPhone": "9847022222",
                                  "diningHall": "Hall B",
                                  "items": [
                                    {"mealTypeId": %d, "quantity": 1},
                                    {"mealTypeId": %d, "quantity": 2}
                                  ]
                                }
                                """.formatted(tomorrow, thaliId, thaliId)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("DUPLICATE_MEAL_TYPE_IN_ORDER"));
    }

    private long createMealType(String centreId, String name, String price, boolean active) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/v1/centres/" + centreId + "/meal-types")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "name": "%s",
                                  "price": %s,
                                  "active": %s
                                }
                                """.formatted(name, price, active)))
                .andExpect(status().isCreated())
                .andReturn();
        JsonNode json = objectMapper.readTree(result.getResponse().getContentAsString());
        return json.get("id").asLong();
    }
}
