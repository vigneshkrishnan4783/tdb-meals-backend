package in.tdb.meals.meal;

import in.tdb.meals.error.BusinessRuleException;
import in.tdb.meals.error.ResourceNotFoundException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class MealTypeService {

    private final MealTypeRepository mealTypeRepository;
    private final Clock clock;

    public MealTypeService(MealTypeRepository mealTypeRepository, Clock clock) {
        this.mealTypeRepository = mealTypeRepository;
        this.clock = clock;
    }

    @Transactional
    public MealTypeResponse create(String centreId, CreateMealTypeRequest request) {
        String normalizedCentre = normalizeCentreId(centreId);
        String trimmedName = request.name().trim();

        if (mealTypeRepository.existsByCentreIdAndNameIgnoreCase(normalizedCentre, trimmedName)) {
            throw new BusinessRuleException(
                    HttpStatus.CONFLICT,
                    "DUPLICATE_MEAL_TYPE",
                    "Meal type '" + trimmedName + "' already exists for centre '" + normalizedCentre + "'"
            );
        }

        BigDecimal normalizedPrice = request.price().setScale(2, RoundingMode.HALF_UP);
        boolean isActive = request.active() == null || request.active();
        MealType saved = mealTypeRepository.save(
                new MealType(normalizedCentre, trimmedName, normalizedPrice, isActive, request.dailyLimit(), clock.instant())
        );
        return MealTypeResponse.from(saved);
    }

    @Transactional(readOnly = true)
    public List<MealTypeResponse> list(String centreId, boolean activeOnly) {
        String normalizedCentre = normalizeCentreId(centreId);
        List<MealType> meals = activeOnly
                ? mealTypeRepository.findByCentreIdAndActiveTrueOrderByIdAsc(normalizedCentre)
                : mealTypeRepository.findByCentreIdOrderByIdAsc(normalizedCentre);
        return meals.stream().map(MealTypeResponse::from).toList();
    }

    @Transactional(readOnly = true)
    public MealTypeResponse get(String centreId, Long mealTypeId) {
        String normalizedCentre = normalizeCentreId(centreId);
        MealType mealType = mealTypeRepository.findByIdAndCentreId(mealTypeId, normalizedCentre)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "MEAL_TYPE_NOT_FOUND",
                        "Meal type " + mealTypeId + " not found for centre '" + normalizedCentre + "'"
                ));
        return MealTypeResponse.from(mealType);
    }

    @Transactional
    public MealTypeResponse update(String centreId, Long mealTypeId, UpdateMealTypeRequest request) {
        String normalizedCentre = normalizeCentreId(centreId);
        MealType mealType = mealTypeRepository.findByIdAndCentreId(mealTypeId, normalizedCentre)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "MEAL_TYPE_NOT_FOUND",
                        "Meal type " + mealTypeId + " not found for centre '" + normalizedCentre + "'"
                ));

        if (request.name() != null) {
            String trimmedName = request.name().trim();
            if (trimmedName.isEmpty()) {
                throw new BusinessRuleException(
                        HttpStatus.BAD_REQUEST,
                        "INVALID_MEAL_NAME",
                        "Meal name cannot be blank"
                );
            }
            if (mealTypeRepository.existsByCentreIdAndNameIgnoreCaseAndIdNot(
                    normalizedCentre, trimmedName, mealTypeId)) {
                throw new BusinessRuleException(
                        HttpStatus.CONFLICT,
                        "DUPLICATE_MEAL_TYPE",
                        "Meal type '" + trimmedName + "' already exists for centre '" + normalizedCentre + "'"
                );
            }
            mealType.setName(trimmedName);
        }

        if (request.price() != null) {
            mealType.setPrice(request.price().setScale(2, RoundingMode.HALF_UP));
        }

        if (request.active() != null) {
            mealType.setActive(request.active());
        }

        if (Boolean.TRUE.equals(request.clearDailyLimit())) {
            mealType.setDailyLimit(null);
        } else if (request.dailyLimit() != null) {
            mealType.setDailyLimit(request.dailyLimit());
        }

        mealType.setUpdatedAt(clock.instant());
        return MealTypeResponse.from(mealTypeRepository.save(mealType));
    }

    public static String normalizeCentreId(String centreId) {
        if (centreId == null || centreId.trim().isEmpty()) {
            throw new BusinessRuleException(
                    HttpStatus.BAD_REQUEST,
                    "INVALID_CENTRE_ID",
                    "Centre ID must not be blank"
            );
        }
        return centreId.trim();
    }
}
