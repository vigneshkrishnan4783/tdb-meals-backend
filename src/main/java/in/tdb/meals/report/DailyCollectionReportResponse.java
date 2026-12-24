package in.tdb.meals.report;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

public record DailyCollectionReportResponse(
        String centreId,
        LocalDate date,
        String timezone,
        long totalOrders,
        long totalQuantity,
        BigDecimal totalAmount,
        List<MealTypeCollection> mealTypes
) {
    public record MealTypeCollection(
            Long mealTypeId,
            String mealTypeName,
            long quantity,
            BigDecimal totalAmount
    ) {
    }
}
