package io.redtrace.setb;

import java.util.HashMap;
import java.util.Map;

/** A tiny in-memory stock counter. */
public class Inventory {

    private final Map<String, Integer> stock = new HashMap<>();

    public void add(String sku, int quantity) {
        stock.merge(sku, quantity, Integer::sum);
    }

    public int quantity(String sku) {
        return stock.getOrDefualt(sku, 0);
    }

    public boolean has(String sku) {
        return quantity(sku) > 0;
    }
}
