package in.tdb.meals.order;

import in.tdb.meals.error.BusinessRuleException;
import in.tdb.meals.error.ResourceNotFoundException;
import in.tdb.meals.meal.MealType;
import in.tdb.meals.meal.MealTypeRepository;
import in.tdb.meals.meal.MealTypeService;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class OrderService {

    private final MealOrderRepository orderRepository;
    private final MealTypeRepository mealTypeRepository;
    private final Clock clock;

    public OrderService(
            MealOrderRepository orderRepository,
            MealTypeRepository mealTypeRepository,
            Clock clock) {
        this.orderRepository = orderRepository;
        this.mealTypeRepository = mealTypeRepository;
        this.clock = clock;
    }

    @Transactional
    public OrderResponse createOrder(String centreId, CreateOrderRequest request) {
        String normalizedCentre = MealTypeService.normalizeCentreId(centreId);
        LocalDate todayIst = LocalDate.now(clock);
        if (request.mealDate().isBefore(todayIst)) {
            throw new BusinessRuleException(
                    HttpStatus.BAD_REQUEST,
                    "PAST_MEAL_DATE",
                    "Meal date cannot be in the past"
            );
        }

        Set<Long> seenMealTypeIds = new HashSet<>();
        for (CreateOrderRequest.OrderItemRequest itemRequest : request.items()) {
            if (!seenMealTypeIds.add(itemRequest.mealTypeId())) {
                throw new BusinessRuleException(
                        HttpStatus.BAD_REQUEST,
                        "DUPLICATE_MEAL_TYPE_IN_ORDER",
                        "Duplicate mealTypeId " + itemRequest.mealTypeId()
                                + " in order items; combine quantities into a single line item"
                );
            }
        }

        List<Long> mealTypeIds = new ArrayList<>(seenMealTypeIds);

        Map<Long, MealType> mealTypesById = mealTypeRepository.findByCentreIdAndIdIn(normalizedCentre, mealTypeIds)
                .stream()
                .collect(Collectors.toMap(MealType::getId, Function.identity()));

        List<OrderItem> orderItems = new ArrayList<>();
        BigDecimal totalAmount = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);

        for (CreateOrderRequest.OrderItemRequest itemRequest : request.items()) {
            MealType mealType = mealTypesById.get(itemRequest.mealTypeId());
            if (mealType == null) {
                throw new ResourceNotFoundException(
                        "MEAL_TYPE_NOT_FOUND",
                        "Meal type " + itemRequest.mealTypeId() + " not found for centre '" + normalizedCentre + "'"
                );
            }
            if (!mealType.isActive()) {
                throw new BusinessRuleException(
                        HttpStatus.CONFLICT,
                        "INACTIVE_MEAL_TYPE",
                        "Meal type '" + mealType.getName() + "' is inactive and cannot be ordered"
                );
            }

            BigDecimal unitPrice = mealType.getPrice().setScale(2, RoundingMode.HALF_UP);
            BigDecimal lineTotal = unitPrice
                    .multiply(BigDecimal.valueOf(itemRequest.quantity()))
                    .setScale(2, RoundingMode.HALF_UP);
            totalAmount = totalAmount.add(lineTotal);

            orderItems.add(new OrderItem(
                    mealType.getId(),
                    mealType.getName(),
                    unitPrice,
                    itemRequest.quantity(),
                    lineTotal
            ));
        }

        MealOrder order = new MealOrder(
                normalizedCentre,
                request.mealDate(),
                request.pilgrimName().trim(),
                normalizePhone(request.pilgrimPhone()),
                request.diningHall().trim(),
                OrderStatus.CONFIRMED,
                totalAmount,
                clock.instant()
        );
        for (OrderItem item : orderItems) {
            order.addItem(item);
        }

        MealOrder saved = orderRepository.save(order);
        return OrderResponse.from(saved);
    }

    @Transactional(readOnly = true)
    public OrderResponse getOrder(Long orderId) {
        MealOrder order = orderRepository.findDetailedById(orderId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "ORDER_NOT_FOUND",
                        "Order " + orderId + " not found"
                ));
        return OrderResponse.from(order);
    }

    public static String normalizePhone(String rawPhone) {
        return rawPhone.replaceAll("[\\s\\-]", "").trim();
    }
}
