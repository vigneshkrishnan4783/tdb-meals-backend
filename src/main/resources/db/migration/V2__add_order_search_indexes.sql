-- Composite indexes aligned with dining hall staff search patterns and stable pagination
CREATE INDEX idx_orders_centre_date_status_created_id
    ON orders (centre_id, meal_date, status, created_at DESC, id DESC);

CREATE INDEX idx_orders_centre_phone_created_id
    ON orders (centre_id, pilgrim_phone, created_at DESC, id DESC);

CREATE INDEX idx_orders_centre_status_created_id
    ON orders (centre_id, status, created_at DESC, id DESC);

CREATE INDEX idx_orders_centre_created_id
    ON orders (centre_id, created_at DESC, id DESC);

CREATE INDEX idx_order_items_order_id
    ON order_items (order_id);

CREATE INDEX idx_meal_types_centre_id
    ON meal_types (centre_id);
