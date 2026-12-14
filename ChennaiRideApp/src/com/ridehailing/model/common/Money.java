package com.ridehailing.model.common;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.util.Locale;
import java.util.Objects;

/**
 * Immutable value object representing Indian Rupees (INR),
 * always scaled to 2 decimal places using HALF_UP rounding and never negative.
 */
public final class Money implements Comparable<Money> {

    public static final Money ZERO = new Money(BigDecimal.ZERO);

    private static final ThreadLocal<DecimalFormat> FORMATTER = ThreadLocal.withInitial(() -> {
        DecimalFormatSymbols symbols = DecimalFormatSymbols.getInstance(Locale.US);
        return new DecimalFormat("#,##0.00", symbols);
    });

    private final BigDecimal amount;

    private Money(BigDecimal amount) {
        if (amount == null) {
            throw new IllegalArgumentException("Money amount cannot be null");
        }
        BigDecimal scaled = amount.setScale(2, RoundingMode.HALF_UP);
        if (scaled.compareTo(BigDecimal.ZERO) < 0) {
            throw new IllegalArgumentException("Money amount cannot be negative: " + scaled);
        }
        this.amount = scaled;
    }

    public static Money of(long rupees) {
        if (rupees < 0) {
            throw new IllegalArgumentException("Money amount cannot be negative: " + rupees);
        }
        return rupees == 0 ? ZERO : new Money(BigDecimal.valueOf(rupees));
    }

    public static Money of(String rupees) {
        if (rupees == null || rupees.isBlank()) {
            throw new IllegalArgumentException("Money string cannot be null or blank");
        }
        try {
            return new Money(new BigDecimal(rupees.trim()));
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException("Invalid money string: " + rupees, e);
        }
    }

    public static Money of(BigDecimal amount) {
        return new Money(amount);
    }

    public BigDecimal getAmount() {
        return amount;
    }

    public Money plus(Money other) {
        Objects.requireNonNull(other, "Cannot add null Money");
        return new Money(this.amount.add(other.amount));
    }

    public Money minus(Money other) {
        Objects.requireNonNull(other, "Cannot subtract null Money");
        BigDecimal result = this.amount.subtract(other.amount);
        if (result.compareTo(BigDecimal.ZERO) < 0) {
            throw new IllegalArgumentException(
                    "Money subtraction resulted in negative amount: " + this + " - " + other);
        }
        return new Money(result);
    }

    public Money times(double factor) {
        if (Double.isNaN(factor) || Double.isInfinite(factor) || factor < 0) {
            throw new IllegalArgumentException("Multiplier cannot be negative or non-finite: " + factor);
        }
        return new Money(this.amount.multiply(BigDecimal.valueOf(factor)));
    }

    public Money times(long factor) {
        if (factor < 0) {
            throw new IllegalArgumentException("Multiplier cannot be negative: " + factor);
        }
        return new Money(this.amount.multiply(BigDecimal.valueOf(factor)));
    }

    public Money times(BigDecimal factor) {
        Objects.requireNonNull(factor, "Multiplier cannot be null");
        if (factor.compareTo(BigDecimal.ZERO) < 0) {
            throw new IllegalArgumentException("Multiplier cannot be negative: " + factor);
        }
        return new Money(this.amount.multiply(factor));
    }

    public Money percent(int percentage) {
        if (percentage < 0) {
            throw new IllegalArgumentException("Percentage cannot be negative: " + percentage);
        }
        BigDecimal pctAmount = this.amount
                .multiply(BigDecimal.valueOf(percentage))
                .divide(BigDecimal.valueOf(100), 2, RoundingMode.HALF_UP);
        return new Money(pctAmount);
    }

    public boolean isGreaterThan(Money other) {
        Objects.requireNonNull(other, "Cannot compare with null Money");
        return this.amount.compareTo(other.amount) > 0;
    }

    public boolean isLessThan(Money other) {
        Objects.requireNonNull(other, "Cannot compare with null Money");
        return this.amount.compareTo(other.amount) < 0;
    }

    public Money max(Money other) {
        Objects.requireNonNull(other, "Cannot compare with null Money");
        return this.amount.compareTo(other.amount) >= 0 ? this : other;
    }

    public Money min(Money other) {
        Objects.requireNonNull(other, "Cannot compare with null Money");
        return this.amount.compareTo(other.amount) <= 0 ? this : other;
    }

    public boolean isZero() {
        return this.amount.compareTo(BigDecimal.ZERO) == 0;
    }

    @Override
    public int compareTo(Money other) {
        return this.amount.compareTo(other.amount);
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof Money other)) {
            return false;
        }
        return this.amount.compareTo(other.amount) == 0;
    }

    @Override
    public int hashCode() {
        return Objects.hash(amount);
    }

    @Override
    public String toString() {
        return "₹" + FORMATTER.get().format(amount);
    }
}
