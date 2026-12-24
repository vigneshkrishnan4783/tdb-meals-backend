package in.tdb.meals;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import in.tdb.meals.config.TimeConfig;
import in.tdb.meals.meal.MealTypeRepository;
import in.tdb.meals.order.MealOrderRepository;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

@SpringBootTest
@AutoConfigureMockMvc
class OrderSearchIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private MealOrderRepository orderRepository;

    @Autowired
    private MealTypeRepository mealTypeRepository;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private LocalDate tomorrow;
    private LocalDate dayAfter;
    private long pambaThaliId;
    private long nilakkalThaliId;

    @BeforeEach
    void setUp() throws Exception {
        orderRepository.deleteAll();
        mealTypeRepository.deleteAll();
        tomorrow = LocalDate.now(TimeConfig.IST).plusDays(1);
        dayAfter = tomorrow.plusDays(1);
        pambaThaliId = createMealType("pamba", "Veg Lunch Thali", "60.00");
        nilakkalThaliId = createMealType("nilakkal", "Veg Lunch Thali", "60.00");
    }

    @Test
    void searchingByPhoneReturnsOnlyThatPilgrimsOrdersForCentre() throws Exception {
        placeOrder("pamba", tomorrow, "Arjun Nair", "9847011111", pambaThaliId, 1);
        placeOrder("pamba", dayAfter, "Arjun Nair", "9847011111", pambaThaliId, 2);
        placeOrder("pamba", tomorrow, "Meera Pillai", "9847022222", pambaThaliId, 1);
        placeOrder("nilakkal", tomorrow, "Arjun Nair", "9847011111", nilakkalThaliId, 1);

        mockMvc.perform(get("/api/v1/centres/pamba/orders")
                        .param("phone", "9847011111"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(2))
                .andExpect(jsonPath("$.items", hasSize(2)))
                .andExpect(jsonPath("$.items[0].pilgrimPhone").value("9847011111"))
                .andExpect(jsonPath("$.items[1].pilgrimPhone").value("9847011111"))
                .andExpect(jsonPath("$.items[0].centreId").value("pamba"))
                .andExpect(jsonPath("$.items[1].centreId").value("pamba"));

        // Searching with spaces/hyphens normalizes to the same stored phone
        mockMvc.perform(get("/api/v1/centres/pamba/orders")
                        .param("phone", "98470-11111"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(2));
    }

    @Test
    void paginationReturnsStableOrderedPagesWithNoRepeatsOrGaps() throws Exception {
        Set<Long> createdIds = new HashSet<>();
        for (int i = 1; i <= 7; i++) {
            long id = placeOrder("pamba", tomorrow, "Pilgrim " + i, "984700000" + i, pambaThaliId, 1);
            createdIds.add(id);
        }

        List<Long> page0Ids = fetchOrderIds("pamba", 0, 3);
        List<Long> page1Ids = fetchOrderIds("pamba", 1, 3);
        List<Long> page2Ids = fetchOrderIds("pamba", 2, 3);

        assertThat(page0Ids).hasSize(3);
        assertThat(page1Ids).hasSize(3);
        assertThat(page2Ids).hasSize(1);

        List<Long> combined = new ArrayList<>();
        combined.addAll(page0Ids);
        combined.addAll(page1Ids);
        combined.addAll(page2Ids);

        // No duplicates and no missing IDs across pages
        assertThat(combined).hasSize(7);
        assertThat(new HashSet<>(combined)).isEqualTo(createdIds);
        assertThat(page0Ids).doesNotContainAnyElementsOf(page1Ids);
        assertThat(page1Ids).doesNotContainAnyElementsOf(page2Ids);
    }

    @Test
    void filtersByDateAndStatusAndRejectsInvalidPagination() throws Exception {
        placeOrder("pamba", tomorrow, "Pilgrim A", "9847033333", pambaThaliId, 1);
        placeOrder("pamba", dayAfter, "Pilgrim B", "9847044444", pambaThaliId, 2);

        mockMvc.perform(get("/api/v1/centres/pamba/orders")
                        .param("date", tomorrow.toString())
                        .param("status", "CONFIRMED"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.items[0].pilgrimName").value("Pilgrim A"))
                .andExpect(jsonPath("$.items[0].items", hasSize(1)));

        mockMvc.perform(get("/api/v1/centres/pamba/orders")
                        .param("page", "-1"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_PAGINATION"));

        mockMvc.perform(get("/api/v1/centres/pamba/orders")
                        .param("size", "101"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_PAGINATION"));
    }

    @Test
    void commonSearchQueriesUseCompositeIndexesInsteadOfFullTableScan() throws Exception {
        for (int i = 0; i < 15; i++) {
            placeOrder("pamba", tomorrow, "Pilgrim " + i, "98471000" + String.format("%02d", i), pambaThaliId, 1);
        }

        String phonePlan = jdbcTemplate.queryForObject(
                "EXPLAIN SELECT * FROM orders WHERE centre_id = 'pamba' AND pilgrim_phone = '9847100001' "
                        + "ORDER BY created_at DESC, id DESC LIMIT 20",
                String.class
        );
        assertThat(phonePlan).containsIgnoringCase("IDX_ORDERS_CENTRE_PHONE_CREATED_ID");
        assertThat(phonePlan).doesNotContainIgnoringCase("tableScan");

        String dateStatusPlan = jdbcTemplate.queryForObject(
                "EXPLAIN SELECT * FROM orders WHERE centre_id = 'pamba' AND meal_date = '" + tomorrow
                        + "' AND status = 'CONFIRMED' ORDER BY created_at DESC, id DESC LIMIT 20",
                String.class
        );
        assertThat(dateStatusPlan).containsIgnoringCase("IDX_ORDERS_CENTRE_DATE_STATUS_CREATED_ID");
        assertThat(dateStatusPlan).doesNotContainIgnoringCase("tableScan");
    }

    private List<Long> fetchOrderIds(String centreId, int page, int size) throws Exception {
        MvcResult result = mockMvc.perform(get("/api/v1/centres/" + centreId + "/orders")
                        .param("page", String.valueOf(page))
                        .param("size", String.valueOf(size)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.page").value(page))
                .andExpect(jsonPath("$.size").value(size))
                .andReturn();
        JsonNode root = objectMapper.readTree(result.getResponse().getContentAsString());
        List<Long> ids = new ArrayList<>();
        for (JsonNode item : root.get("items")) {
            ids.add(item.get("id").asLong());
        }
        return ids;
    }

    private long createMealType(String centreId, String name, String price) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/v1/centres/" + centreId + "/meal-types")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name": "%s", "price": %s, "active": true}
                                """.formatted(name, price)))
                .andExpect(status().isCreated())
                .andReturn();
        return objectMapper.readTree(result.getResponse().getContentAsString()).get("id").asLong();
    }

    private long placeOrder(
            String centreId, LocalDate mealDate, String name, String phone, long mealTypeId, int qty)
            throws Exception {
        MvcResult result = mockMvc.perform(post("/api/v1/centres/" + centreId + "/orders")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "mealDate": "%s",
                                  "pilgrimName": "%s",
                                  "pilgrimPhone": "%s",
                                  "diningHall": "Main Hall",
                                  "items": [{"mealTypeId": %d, "quantity": %d}]
                                }
                                """.formatted(mealDate, name, phone, mealTypeId, qty)))
                .andExpect(status().isCreated())
                .andReturn();
        return objectMapper.readTree(result.getResponse().getContentAsString()).get("id").asLong();
    }
}
