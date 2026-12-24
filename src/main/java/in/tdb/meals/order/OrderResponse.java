package in.tdb.meals.order;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

public record OrderResponse(
        Long id,
        String centreId,
        LocalDate mealDate,
        String pilgrimName,
        String pilgrimPhone,
        String diningHall,
        OrderStatus status,
        BigDecimal totalAmount,
        Instant createdAt,
        Instant cancelledAt,
        List<OrderItemResponse> items
) {
    public record OrderItemResponse(
            Long mealTypeId,
            String mealTypeName,
            BigDecimal unitPrice,
            int quantity,
            BigDecimal lineTotal
    ) {
        public static OrderItemResponse from(OrderItem item) {
            return new OrderItemResponse(
                    item.getMealTypeId(),
                    item.getMealTypeName(),
                    item.getUnitPrice(),
                    item.getQuantity(),
                    item.getLineTotal()
            );
        }
    }

    public static OrderResponse from(MealOrder order) {
        return from(order, order.getItems());
    }

    public static OrderResponse from(MealOrder order, List<OrderItem> items) {
        List<OrderItemResponse> itemResponses = items.stream()
                .map(OrderItemResponse::from)
                .toList();
        return new OrderResponse(
                order.getId(),
                order.getCentreId(),
                order.getMealDate(),
                order.getPilgrimName(),
                order.getPilgrimPhone(),
                order.getDiningHall(),
                order.getStatus(),
                order.getTotalAmount(),
                order.getCreatedAt(),
                order.getCancelledAt(),
                itemResponses
        );
    }
}
