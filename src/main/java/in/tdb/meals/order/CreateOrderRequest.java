package in.tdb.meals.order;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;
import java.util.List;

public record CreateOrderRequest(
        @NotNull(message = "Meal date is required")
        LocalDate mealDate,

        @NotBlank(message = "Pilgrim name is required")
        @Size(max = 120, message = "Pilgrim name must be at most 120 characters")
        String pilgrimName,

        @NotBlank(message = "Pilgrim phone is required")
        @Pattern(
                regexp = "^\\+?[0-9][0-9\\s\\-]{8,18}$",
                message = "Pilgrim phone must be a valid phone number"
        )
        String pilgrimPhone,

        @NotBlank(message = "Dining hall is required")
        @Size(max = 120, message = "Dining hall must be at most 120 characters")
        String diningHall,

        @NotEmpty(message = "Order must contain at least one meal item")
        @Valid
        List<OrderItemRequest> items
) {
    public record OrderItemRequest(
            @NotNull(message = "Meal type id is required")
            Long mealTypeId,

            @NotNull(message = "Quantity is required")
            @Min(value = 1, message = "Quantity must be at least 1")
            Integer quantity
    ) {
    }
}
