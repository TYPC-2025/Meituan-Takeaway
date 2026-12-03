package com.example.order.utils;

import org.junit.Test;
import java.math.BigDecimal;
import static org.junit.Assert.*;

public class MoneyTest {
    @Test
    public void format_keepsTwoDecimals() {
        assertEquals("12.00", Money.format(new BigDecimal("12")));
        assertEquals("0.00", Money.format(BigDecimal.ZERO));
    }

    @Test
    public void format_roundsHalfUp() {
        assertEquals("10.01", Money.format(new BigDecimal("10.005")));
        assertEquals("3.15", Money.format(new BigDecimal("3.146")));
        assertEquals("3.14", Money.format(new BigDecimal("3.144")));
    }

    @Test
    public void format_handlesNegativeAndLarge() {
        assertEquals("-2.50", Money.format(new BigDecimal("-2.5")));
        assertEquals("99999999.99", Money.format(new BigDecimal("99999999.994")));
    }
}
