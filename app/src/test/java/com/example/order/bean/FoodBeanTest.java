package com.example.order.bean;

import org.junit.Test;
import java.util.Arrays;
import static org.junit.Assert.*;

public class FoodBeanTest {
    private FoodBean bean(long foodId, long skuId, Long... options) {
        FoodBean b = new FoodBean();
        b.setFoodId((int) foodId);
        b.skuId = skuId;
        b.optionIds = Arrays.asList(options);
        return b;
    }

    @Test
    public void cartKey_normalizesOptionOrder() {
        FoodBean a = bean(101, 202L, 1L, 3L, 2L);
        FoodBean b = bean(101, 202L, 2L, 3L, 1L);
        assertEquals(a.cartKey(), b.cartKey());
    }

    @Test
    public void cartKey_differsBySkuOrProduct() {
        FoodBean a = bean(101, 202L, 1L);
        FoodBean b = bean(101, 203L, 1L);
        FoodBean c = bean(102, 202L, 1L);
        assertNotEquals(a.cartKey(), b.cartKey());
        assertNotEquals(a.cartKey(), c.cartKey());
    }

    @Test
    public void displayName_appendsSelection() {
        FoodBean b = new FoodBean();
        b.setFoodName("招牌饭");
        b.selectionText = "大份 / 微辣";
        assertEquals("招牌饭\n大份 / 微辣", b.displayName());
        b.selectionText = "";
        assertEquals("招牌饭", b.displayName());
    }
}
