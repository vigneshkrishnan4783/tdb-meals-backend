package in.tdb.meals.report;

import java.math.BigDecimal;

public record DailyCollectionRow(
        Long mealTypeId,
        String mealTypeName,
        long quantity,
        BigDecimal totalAmount
) {
}
