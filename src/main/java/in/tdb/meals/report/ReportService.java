package in.tdb.meals.report;

import in.tdb.meals.config.TimeConfig;
import in.tdb.meals.meal.MealTypeService;
import in.tdb.meals.order.MealOrderRepository;
import in.tdb.meals.order.OrderItemRepository;
import in.tdb.meals.order.OrderStatus;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ReportService {

    private final MealOrderRepository orderRepository;
    private final OrderItemRepository orderItemRepository;

    public ReportService(
            MealOrderRepository orderRepository,
            OrderItemRepository orderItemRepository) {
        this.orderRepository = orderRepository;
        this.orderItemRepository = orderItemRepository;
    }

    @Transactional(readOnly = true)
    public DailyCollectionReportResponse getDailyCollection(String centreId, LocalDate date) {
        String normalizedCentre = MealTypeService.normalizeCentreId(centreId);

        Instant startInclusive = date.atStartOfDay(TimeConfig.IST).toInstant();
        Instant endExclusive = date.plusDays(1).atStartOfDay(TimeConfig.IST).toInstant();

        long totalOrders = orderRepository
                .countByCentreIdAndStatusAndCreatedAtGreaterThanEqualAndCreatedAtLessThan(
                        normalizedCentre, OrderStatus.CONFIRMED, startInclusive, endExclusive);

        List<DailyCollectionRow> rows = orderItemRepository.aggregateDailyCollection(
                normalizedCentre, OrderStatus.CONFIRMED, startInclusive, endExclusive);

        List<DailyCollectionReportResponse.MealTypeCollection> mealTypes = rows.stream()
                .map(row -> new DailyCollectionReportResponse.MealTypeCollection(
                        row.mealTypeId(),
                        row.mealTypeName(),
                        row.quantity(),
                        row.totalAmount().setScale(2, RoundingMode.HALF_UP)
                ))
                .toList();

        long totalQuantity = mealTypes.stream()
                .mapToLong(DailyCollectionReportResponse.MealTypeCollection::quantity)
                .sum();

        BigDecimal totalAmount = mealTypes.stream()
                .map(DailyCollectionReportResponse.MealTypeCollection::totalAmount)
                .reduce(BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP), BigDecimal::add);

        return new DailyCollectionReportResponse(
                normalizedCentre,
                date,
                TimeConfig.IST.getId(),
                totalOrders,
                totalQuantity,
                totalAmount,
                mealTypes
        );
    }
}
