package in.tdb.meals.meal;

import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/centres/{centreId}/meal-types")
public class MealTypeController {

    private final MealTypeService mealTypeService;

    public MealTypeController(MealTypeService mealTypeService) {
        this.mealTypeService = mealTypeService;
    }

    @PostMapping
    public ResponseEntity<MealTypeResponse> create(
            @PathVariable String centreId,
            @Valid @RequestBody CreateMealTypeRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(mealTypeService.create(centreId, request));
    }

    @GetMapping
    public List<MealTypeResponse> list(
            @PathVariable String centreId,
            @RequestParam(defaultValue = "false") boolean activeOnly) {
        return mealTypeService.list(centreId, activeOnly);
    }

    @GetMapping("/{mealTypeId}")
    public MealTypeResponse get(
            @PathVariable String centreId,
            @PathVariable Long mealTypeId) {
        return mealTypeService.get(centreId, mealTypeId);
    }

    @PatchMapping("/{mealTypeId}")
    public MealTypeResponse update(
            @PathVariable String centreId,
            @PathVariable Long mealTypeId,
            @Valid @RequestBody UpdateMealTypeRequest request) {
        return mealTypeService.update(centreId, mealTypeId, request);
    }
}
