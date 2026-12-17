package com.aeglen.aio.config;

import java.util.List;

/**
 * Eating rules. The effective threshold each time is {@code eatAtHpPercent ± eatJitterPercent}
 * (uniform) so eating does not happen at an exact, fingerprintable HP value.
 */
public record FoodConfig(List<Integer> foodItemIds, int eatAtHpPercent, int eatJitterPercent, int minFoodToContinue, int withdrawQuantity) {

    public FoodConfig {
        foodItemIds = Checks.list(foodItemIds, "food.foodItemIds");
        Checks.range(eatAtHpPercent, 1, 99, "food.eatAtHpPercent");
        Checks.range(eatJitterPercent, 0, 25, "food.eatJitterPercent");
        Checks.require(eatAtHpPercent - eatJitterPercent >= 1 && eatAtHpPercent + eatJitterPercent <= 99,
                "food.eatAtHpPercent ± jitter must stay within [1,99]");
        Checks.range(minFoodToContinue, 0, 28, "food.minFoodToContinue");
        Checks.range(withdrawQuantity, 0, 28, "food.withdrawQuantity");
        Checks.require(foodItemIds.isEmpty() || withdrawQuantity >= minFoodToContinue,
                "food.withdrawQuantity must be >= minFoodToContinue");
    }
}
