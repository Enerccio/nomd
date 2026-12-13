package com.github.enerccio.nomd.domain.service.impl;

import com.github.enerccio.nomd.domain.model.impl.Food;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/** A search of a food's name: the foods named by it before those that only contain it, from the databases too. */
class FoodNameFirstTest {

    private static Food food(String name) {
        Food food = new Food();
        food.setName(name);
        return food;
    }

    private static List<String> names(List<Food> foods) {
        return foods.stream().map(Food::getName).toList();
    }

    @Test
    void theNameIsTheTextOrStartsWithItAsWholeWords() {
        assertThat(FoodServiceImpl.nameTier("egg", "egg")).isZero();
        assertThat(FoodServiceImpl.nameTier("egg", "eggs")).isZero();
        assertThat(FoodServiceImpl.nameTier("eggs", "egg")).isZero();
        assertThat(FoodServiceImpl.nameTier("egg", "egg, whole, raw")).isEqualTo(1);
        assertThat(FoodServiceImpl.nameTier("egg", "eggs, scrambled")).isEqualTo(1);
        assertThat(FoodServiceImpl.nameTier("eggs", "egg, whole, raw")).isEqualTo(1);
        assertThat(FoodServiceImpl.nameTier("berries", "berry, mixed")).isEqualTo(1);
        assertThat(FoodServiceImpl.nameTier("egg", "eggs (10 pcs)")).isEqualTo(1);
        assertThat(FoodServiceImpl.nameTier("chili", "chili 2026-11-03")).isEqualTo(1);
        assertThat(FoodServiceImpl.nameTier("egg", "egg spread 240722")).isEqualTo(2);
        assertThat(FoodServiceImpl.nameTier("tomatoes", "tomato, red")).isEqualTo(1);
        assertThat(FoodServiceImpl.nameTier("egg", "eggplant, raw")).isEqualTo(3);
        assertThat(FoodServiceImpl.nameTier("egg", "omelette with egg")).isEqualTo(3);
        assertThat(FoodServiceImpl.nameTier("rice pudding", "rice pudding, homemade")).isEqualTo(1);
    }

    @Test
    void databaseFoodsNamedByTheTextComeBeforeStoredOnesThatOnlyContainIt() {
        List<Food> stored = List.of(food("Egg salad"), food("Eggs, boiled"), food("Breakfast with eggs"));
        List<Food> shared = List.of(food("Eggplant, raw"), food("Pasta, egg"), food("Egg, whole, raw"), food("Egg"));
        assertThat(names(FoodServiceImpl.nameFirst("egg", stored, shared))).containsExactly("Eggs, boiled", "Egg",
                "Egg, whole, raw", "Egg salad", "Breakfast with eggs", "Eggplant, raw", "Pasta, egg");
    }

    @Test
    void onlyAFewDatabaseFoodsGoFirst() {
        List<Food> shared = new ArrayList<>();
        for (int i = 0; i < 10; i++) {
            shared.add(food("Rice, kind " + i));
        }
        List<Food> found = FoodServiceImpl.nameFirst("rice", List.of(food("Fried rice")), shared);
        assertThat(found.indexOf(found.stream().filter(f -> f.getName().equals("Fried rice")).findFirst().orElseThrow()))
                .isEqualTo(FoodServiceImpl.NAMED_FIRST);
        assertThat(found).hasSize(11);
    }
}
