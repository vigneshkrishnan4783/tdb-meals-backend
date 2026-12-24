package in.tdb.meals.meal;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;

public record CreateMealTypeRequest(
        @NotBlank(message = "Meal name is required")
        @Size(max = 120, message = "Meal name must be at most 120 characters")
        String name,

        @NotNull(message = "Price is required")
        @DecimalMin(value = "0.01", message = "Price must be at least 0.01")
        @Digits(integer = 10, fraction = 2, message = "Price must have at most 2 decimal places")
        BigDecimal price,

        Boolean active,

        @Min(value = 1, message = "Daily limit must be at least 1 when specified")
        Integer dailyLimit
) {
}
