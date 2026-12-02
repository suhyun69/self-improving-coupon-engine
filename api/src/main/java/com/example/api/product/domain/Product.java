package com.example.api.product.domain;

import com.example.api.common.exception.InvalidInputException;

import java.time.Instant;
import java.util.Objects;

/**
 * 상품 도메인 모델.
 *
 * <p>상태({@link ProductStatus})는 재고에 따라 스스로 바뀐다. 재고가 0이 되면 SOLD_OUT,
 * 다시 채워지면 ON_SALE 이다.
 */
public class Product {

    public static final int MAX_NAME_LENGTH = 100;

    private final Long id;
    private final String name;
    private final long price;
    private int stock;
    private ProductStatus status;
    private final Instant createdAt;
    private Instant updatedAt;

    private Product(Long id, String name, long price, int stock, ProductStatus status,
                    Instant createdAt, Instant updatedAt) {
        this.id = id;
        this.name = requireValidName(name);
        this.price = requireValidPrice(price);
        this.stock = requireNonNegativeStock(stock);
        this.status = Objects.requireNonNull(status, "status는 필수입니다.");
        this.createdAt = Objects.requireNonNull(createdAt, "createdAt은 필수입니다.");
        this.updatedAt = Objects.requireNonNull(updatedAt, "updatedAt은 필수입니다.");
    }

    public static Product register(String name, long price, int stock, Instant now) {
        return new Product(null, name, price, stock, statusFor(stock), now, now);
    }

    public static Product reconstitute(Long id, String name, long price, int stock, ProductStatus status,
                                       Instant createdAt, Instant updatedAt) {
        Objects.requireNonNull(id, "id는 필수입니다.");
        return new Product(id, name, price, stock, status, createdAt, updatedAt);
    }

    /** 주문 수량만큼 재고를 차감한다. 판매 중이 아니거나 재고가 모자라면 예외. */
    public void decreaseStock(int quantity, Instant now) {
        requirePositiveQuantity(quantity);
        if (status != ProductStatus.ON_SALE || stock < quantity) {
            throw new InsufficientStockException(id, stock, quantity);
        }
        stock -= quantity;
        status = statusFor(stock);
        updatedAt = now;
    }

    /** 주문 취소 등으로 재고를 되돌린다. */
    public void increaseStock(int quantity, Instant now) {
        requirePositiveQuantity(quantity);
        stock += quantity;
        status = statusFor(stock);
        updatedAt = now;
    }

    public boolean isNew() {
        return id == null;
    }

    private static ProductStatus statusFor(int stock) {
        return stock > 0 ? ProductStatus.ON_SALE : ProductStatus.SOLD_OUT;
    }

    private static void requirePositiveQuantity(int quantity) {
        if (quantity < 1) {
            throw new InvalidInputException("quantity는 1 이상이어야 합니다.");
        }
    }

    private static String requireValidName(String name) {
        if (name == null || name.isBlank()) {
            throw new InvalidInputException("name은 필수입니다.");
        }
        if (name.length() > MAX_NAME_LENGTH) {
            throw new InvalidInputException("name은 " + MAX_NAME_LENGTH + "자를 넘을 수 없습니다.");
        }
        return name;
    }

    private static long requireValidPrice(long price) {
        if (price < 1) {
            throw new InvalidInputException("price는 1 이상이어야 합니다.");
        }
        return price;
    }

    private static int requireNonNegativeStock(int stock) {
        if (stock < 0) {
            throw new InvalidInputException("stock은 0 이상이어야 합니다.");
        }
        return stock;
    }

    public Long getId() {
        return id;
    }

    public String getName() {
        return name;
    }

    public long getPrice() {
        return price;
    }

    public int getStock() {
        return stock;
    }

    public ProductStatus getStatus() {
        return status;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }
}
