package in.tdb.meals.order;

import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

@Entity
@Table(name = "orders")
public class MealOrder {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "centre_id", nullable = false, length = 64)
    private String centreId;

    @Column(name = "meal_date", nullable = false)
    private LocalDate mealDate;

    @Column(name = "pilgrim_name", nullable = false, length = 120)
    private String pilgrimName;

    @Column(name = "pilgrim_phone", nullable = false, length = 20)
    private String pilgrimPhone;

    @Column(name = "dining_hall", nullable = false, length = 120)
    private String diningHall;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 32)
    private OrderStatus status;

    @Column(name = "total_amount", nullable = false, precision = 12, scale = 2)
    private BigDecimal totalAmount;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "cancelled_at")
    private Instant cancelledAt;

    @OneToMany(mappedBy = "order", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("id ASC")
    private List<OrderItem> items = new ArrayList<>();

    protected MealOrder() {
    }

    public MealOrder(
            String centreId,
            LocalDate mealDate,
            String pilgrimName,
            String pilgrimPhone,
            String diningHall,
            OrderStatus status,
            BigDecimal totalAmount,
            Instant createdAt) {
        this.centreId = centreId;
        this.mealDate = mealDate;
        this.pilgrimName = pilgrimName;
        this.pilgrimPhone = pilgrimPhone;
        this.diningHall = diningHall;
        this.status = status;
        this.totalAmount = totalAmount;
        this.createdAt = createdAt;
    }

    public void addItem(OrderItem item) {
        item.setOrder(this);
        this.items.add(item);
    }

    public Long getId() {
        return id;
    }

    public String getCentreId() {
        return centreId;
    }

    public LocalDate getMealDate() {
        return mealDate;
    }

    public String getPilgrimName() {
        return pilgrimName;
    }

    public String getPilgrimPhone() {
        return pilgrimPhone;
    }

    public String getDiningHall() {
        return diningHall;
    }

    public OrderStatus getStatus() {
        return status;
    }

    public void setStatus(OrderStatus status) {
        this.status = status;
    }

    public BigDecimal getTotalAmount() {
        return totalAmount;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getCancelledAt() {
        return cancelledAt;
    }

    public void setCancelledAt(Instant cancelledAt) {
        this.cancelledAt = cancelledAt;
    }

    public List<OrderItem> getItems() {
        return items;
    }
}
