package in.tdb.meals.meal;

import java.math.BigDecimal;

public record MealTypeResponse(
        Long id,
        String centreId,
        String name,
        BigDecimal price,
        boolean active,
        Integer dailyLimit
) {
    public static MealTypeResponse from(MealType mealType) {
        return new MealTypeResponse(
                mealType.getId(),
                mealType.getCentreId(),
                mealType.getName(),
                mealType.getPrice(),
                mealType.isActive(),
                mealType.getDailyLimit()
        );
    }
}
