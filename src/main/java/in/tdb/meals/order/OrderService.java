package in.tdb.meals.order;

import in.tdb.meals.error.BusinessRuleException;
import in.tdb.meals.error.ResourceNotFoundException;
import in.tdb.meals.meal.MealType;
import in.tdb.meals.meal.MealTypeRepository;
import in.tdb.meals.meal.MealTypeService;
import jakarta.persistence.criteria.Predicate;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class OrderService {

    private static final int MAX_PAGE_SIZE = 100;

    private final MealOrderRepository orderRepository;
    private final OrderItemRepository orderItemRepository;
    private final MealTypeRepository mealTypeRepository;
    private final Clock clock;

    public OrderService(
            MealOrderRepository orderRepository,
            OrderItemRepository orderItemRepository,
            MealTypeRepository mealTypeRepository,
            Clock clock) {
        this.orderRepository = orderRepository;
        this.orderItemRepository = orderItemRepository;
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

        List<Long> mealTypeIds = seenMealTypeIds.stream().sorted().toList();

        Map<Long, MealType> mealTypesById = mealTypeRepository
                .findByCentreIdAndIdInForUpdate(normalizedCentre, mealTypeIds)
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

            if (mealType.getDailyLimit() != null) {
                long alreadyBooked = orderItemRepository.sumQuantityByMealTypeAndDateAndStatus(
                        mealType.getId(),
                        request.mealDate(),
                        OrderStatus.CONFIRMED
                );
                long remaining = mealType.getDailyLimit() - alreadyBooked;
                if (itemRequest.quantity() > remaining) {
                    throw new BusinessRuleException(
                            HttpStatus.CONFLICT,
                            "DAILY_LIMIT_EXCEEDED",
                            "Daily limit of " + mealType.getDailyLimit() + " exceeded for '"
                                    + mealType.getName() + "' on " + request.mealDate()
                                    + " (remaining: " + Math.max(remaining, 0) + ")"
                    );
                }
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

    @Transactional
    public OrderResponse cancelOrder(Long orderId) {
        MealOrder order = orderRepository.findByIdForUpdate(orderId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "ORDER_NOT_FOUND",
                        "Order " + orderId + " not found"
                ));

        if (order.getStatus() == OrderStatus.CANCELLED) {
            throw new BusinessRuleException(
                    HttpStatus.CONFLICT,
                    "ORDER_ALREADY_CANCELLED",
                    "Order " + orderId + " is already cancelled"
            );
        }

        order.setStatus(OrderStatus.CANCELLED);
        order.setCancelledAt(clock.instant());
        MealOrder saved = orderRepository.save(order);
        List<OrderItem> items = orderItemRepository.findByOrderIdInOrderByIdAsc(List.of(saved.getId()));
        return OrderResponse.from(saved, items);
    }

    @Transactional(readOnly = true)
    public PagedResponse<OrderResponse> searchOrders(
            String centreId,
            LocalDate date,
            OrderStatus status,
            String phone,
            int page,
            int size) {
        String normalizedCentre = MealTypeService.normalizeCentreId(centreId);
        if (page < 0) {
            throw new BusinessRuleException(
                    HttpStatus.BAD_REQUEST,
                    "INVALID_PAGINATION",
                    "Page index must be 0 or greater"
            );
        }
        if (size < 1 || size > MAX_PAGE_SIZE) {
            throw new BusinessRuleException(
                    HttpStatus.BAD_REQUEST,
                    "INVALID_PAGINATION",
                    "Page size must be between 1 and " + MAX_PAGE_SIZE
            );
        }

        Specification<MealOrder> spec = (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            predicates.add(cb.equal(root.get("centreId"), normalizedCentre));
            if (date != null) {
                predicates.add(cb.equal(root.get("mealDate"), date));
            }
            if (status != null) {
                predicates.add(cb.equal(root.get("status"), status));
            }
            if (phone != null) {
                String normalizedPhone = normalizePhone(phone);
                if (!normalizedPhone.isEmpty()) {
                    predicates.add(cb.equal(root.get("pilgrimPhone"), normalizedPhone));
                }
            }
            return cb.and(predicates.toArray(Predicate[]::new));
        };

        Pageable pageable = PageRequest.of(
                page,
                size,
                Sort.by(Sort.Order.desc("createdAt"), Sort.Order.desc("id"))
        );

        Page<MealOrder> orderPage = orderRepository.findAll(spec, pageable);
        List<MealOrder> orders = orderPage.getContent();
        if (orders.isEmpty()) {
            return PagedResponse.of(orderPage, List.of());
        }

        List<Long> orderIds = orders.stream().map(MealOrder::getId).toList();
        Map<Long, List<OrderItem>> itemsByOrderId = orderItemRepository
                .findByOrderIdInOrderByIdAsc(orderIds)
                .stream()
                .collect(Collectors.groupingBy(item -> item.getOrder().getId()));

        List<OrderResponse> responses = orders.stream()
                .map(order -> OrderResponse.from(
                        order,
                        itemsByOrderId.getOrDefault(order.getId(), Collections.emptyList())
                ))
                .toList();

        return PagedResponse.of(orderPage, responses);
    }

    public static String normalizePhone(String rawPhone) {
        return rawPhone.replaceAll("[\\s\\-]", "").trim();
    }
}
