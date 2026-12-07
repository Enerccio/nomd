package com.github.enerccio.nomd.domain.live;

import com.github.enerccio.llm.commons.domain.security.model.User;
import com.github.enerccio.nomd.domain.collections.FoodKind;
import com.github.enerccio.nomd.domain.collections.Nutrient;
import com.github.enerccio.nomd.domain.model.impl.Food;
import com.github.enerccio.nomd.domain.service.DiaryDayService;
import com.github.enerccio.nomd.domain.service.DiaryEntryService;
import com.github.enerccio.nomd.domain.service.FoodService;
import com.github.enerccio.nomd.test.NomdTestBase;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.time.LocalDate;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;

class UserDataChangesTest extends NomdTestBase {

    private static final LocalDate DAY = LocalDate.of(2026, 6, 15);

    @Autowired
    private FoodService foodService;

    @Autowired
    private DiaryEntryService diaryService;

    @Autowired
    private DiaryDayService dayService;

    @Test
    void changesOfTheUsersDataAreToldOncePerTransaction() throws Exception {
        User user = login();
        Food food = new Food();
        food.setName(uniqueName("food"));
        food.setKind(FoodKind.FOOD);
        food = foodService.save(food);
        foodService.setNutrients(food, Map.of(Nutrient.ENERGY, 100.0), null);

        AtomicInteger told = new AtomicInteger();
        AtomicInteger otherTold = new AtomicInteger();
        Runnable stop = UserDataChanges.listen(user.getId(), null, told::incrementAndGet);
        Runnable stopOther = UserDataChanges.listen(user.getId() + 1_000_000, null, otherTold::incrementAndGet);
        try {
            diaryService.log(DAY, food, 150, null, null);
            assertThat(told).hasValue(1);
            dayService.addWater(DAY, 250);
            assertThat(told).hasValue(2);
            assertThat(otherTold).hasValue(0);
        } finally {
            stop.run();
            stopOther.run();
        }
        diaryService.log(DAY, food, 50, null, null);
        assertThat(told).hasValue(2);
    }

    @Test
    void theOriginIsNotTold() {
        AtomicInteger told = new AtomicInteger();
        Object page = new Object();
        Runnable stop = UserDataChanges.listen(42, page, told::incrementAndGet);
        try {
            UserDataChanges.changed(42, page);
            assertThat(told).hasValue(0);
            UserDataChanges.changed(42, new Object());
            UserDataChanges.changed(42, null);
            assertThat(told).hasValue(2);
        } finally {
            stop.run();
        }
    }
}
