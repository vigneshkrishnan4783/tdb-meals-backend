package in.tdb.meals.order;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.math.BigDecimal;

@Entity
@Table(name = "order_items")
public class OrderItem {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "order_id", nullable = false)
    private MealOrder order;

    @Column(name = "meal_type_id", nullable = false)
    private Long mealTypeId;

    @Column(name = "meal_type_name", nullable = false, length = 120)
    private String mealTypeName;

    @Column(name = "unit_price", nullable = false, precision = 12, scale = 2)
    private BigDecimal unitPrice;

    @Column(name = "quantity", nullable = false)
    private int quantity;

    @Column(name = "line_total", nullable = false, precision = 12, scale = 2)
    private BigDecimal lineTotal;

    protected OrderItem() {
    }

    public OrderItem(
            Long mealTypeId,
            String mealTypeName,
            BigDecimal unitPrice,
            int quantity,
            BigDecimal lineTotal) {
        this.mealTypeId = mealTypeId;
        this.mealTypeName = mealTypeName;
        this.unitPrice = unitPrice;
        this.quantity = quantity;
        this.lineTotal = lineTotal;
    }

    void setOrder(MealOrder order) {
        this.order = order;
    }

    public Long getId() {
        return id;
    }

    public MealOrder getOrder() {
        return order;
    }

    public Long getMealTypeId() {
        return mealTypeId;
    }

    public String getMealTypeName() {
        return mealTypeName;
    }

    public BigDecimal getUnitPrice() {
        return unitPrice;
    }

    public int getQuantity() {
        return quantity;
    }

    public BigDecimal getLineTotal() {
        return lineTotal;
    }
}
