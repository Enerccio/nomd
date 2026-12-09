package com.github.enerccio.nomd.domain;

import com.github.enerccio.nomd.domain.collections.Nutrient;
import com.github.enerccio.nomd.domain.model.DiaryOrder;
import com.github.enerccio.nomd.domain.model.MealGroup;
import com.github.enerccio.nomd.domain.model.impl.DiaryEntry;
import com.github.enerccio.nomd.domain.model.impl.Food;
import com.github.enerccio.nomd.domain.service.DiaryEntryService;
import com.github.enerccio.nomd.domain.service.FoodService;
import com.github.enerccio.nomd.test.NomdTestBase;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** The user's groups of foods in a meal: made, joined, named, left, disbanded, moved and copied whole. */
class DiaryBundleTest extends NomdTestBase {

    private static final LocalDate DAY = LocalDate.of(2026, 7, 1);

    @Autowired
    private FoodService foodService;

    @Autowired
    private DiaryEntryService diaryService;

    private Food food(String name) throws Exception {
        Food food = new Food();
        food.setName(uniqueName(name));
        food = foodService.save(food);
        foodService.setNutrients(food, Map.of(Nutrient.ENERGY, 100.0), null);
        return food;
    }

    private List<DiaryEntry> meal(LocalDate day, String key) throws Exception {
        return DiaryOrder.sort(diaryService.findDay(day).stream()
                .filter(entry -> Objects.equals(MealGroup.resolve(MealGroup.DEFAULTS, entry.getMealGroup()), key))
                .toList());
    }

    private DiaryEntry current(DiaryEntry entry) throws Exception {
        return diaryService.findForUser(entry.getUuid());
    }

    private static List<String> names(List<DiaryEntry> entries) {
        return entries.stream().map(entry -> entry.getFood().getName()).toList();
    }

    @Test
    void entriesOfAMealAreGroupedNamedAndLeft() throws Exception {
        login();
        Food tomato = food("tomato");
        Food bread = food("bread");
        Food dressing = food("dressing");
        Food cucumber = food("cucumber");
        DiaryEntry a = diaryService.log(DAY, tomato, 100, null, "Lunch");
        DiaryEntry b = diaryService.log(DAY, bread, 50, null, "Lunch");
        DiaryEntry c = diaryService.log(DAY, dressing, 20, null, "Lunch");
        DiaryEntry tea = diaryService.log(DAY, food("tea"), 200, null, "Snacks");

        // the group stands at the place of its first entry
        String salad = diaryService.bundle(List.of(c, a), "Salad");
        assertThat(names(meal(DAY, "Lunch"))).containsExactly(tomato.getName(), dressing.getName(), bread.getName());
        assertThat(meal(DAY, "Lunch")).filteredOn(entry -> salad.equals(entry.getBundle())).hasSize(2)
                .allSatisfy(entry -> assertThat(entry.getBundleName()).isEqualTo("Salad"));

        // another entry joins: the group keeps its name
        DiaryEntry d = diaryService.log(DAY, cucumber, 80, null, "Lunch");
        String joined = diaryService.bundle(List.of(d, current(a)), null);
        assertThat(meal(DAY, "Lunch")).filteredOn(entry -> joined.equals(entry.getBundle())).hasSize(3)
                .allSatisfy(entry -> assertThat(entry.getBundleName()).isEqualTo("Salad"));
        assertThat(names(meal(DAY, "Lunch"))).containsExactly(tomato.getName(), dressing.getName(), cucumber.getName(),
                bread.getName());

        diaryService.renameBundle(DAY, joined, "Greek salad");
        assertThat(current(c).getBundleName()).isEqualTo("Greek salad");

        // one leaves; two stay a group; one alone is no group
        diaryService.unbundle(List.of(current(c)));
        assertThat(current(c).getBundle()).isNull();
        assertThat(current(a).getBundle()).isEqualTo(joined);
        diaryService.unbundle(List.of(current(d)));
        assertThat(current(a).getBundle()).isNull();
        assertThat(current(a).getBundleName()).isNull();

        assertThatThrownBy(() -> diaryService.bundle(List.of(current(a), tea), null))
                .as("one meal only").isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> diaryService.bundle(List.of(current(a)), null))
                .as("two at least").isInstanceOf(IllegalArgumentException.class);

        String again = diaryService.bundle(List.of(current(a), current(b)), "");
        assertThat(current(b).getBundleName()).isNull();
        diaryService.disband(DAY, again);
        assertThat(meal(DAY, "Lunch")).allSatisfy(entry -> assertThat(entry.getBundle()).isNull());
    }

    @Test
    void aGroupMovesAndIsCopiedWhole() throws Exception {
        login();
        DiaryEntry a = diaryService.log(DAY, food("rice"), 100, null, "Lunch");
        DiaryEntry b = diaryService.log(DAY, food("curry"), 200, null, "Lunch");
        DiaryEntry c = diaryService.log(DAY, food("soup"), 300, null, "Dinner");
        String bowl = diaryService.bundle(List.of(a, b), "Bowl");

        // the whole group dragged to dinner, before the soup: still a group
        diaryService.arrange(DAY, "Dinner", List.of(current(a), current(b), c));
        assertThat(meal(DAY, "Lunch")).isEmpty();
        assertThat(meal(DAY, "Dinner")).extracting(DiaryEntry::getBundle).containsExactly(bowl, bowl, null);

        // copied to the next day: a new group of the copies with the name; one copied alone is in none
        List<DiaryEntry> copies = diaryService.copy(List.of(current(a), current(b)), DAY.plusDays(1), "Lunch");
        assertThat(copies).extracting(DiaryEntry::getBundle).doesNotContainNull().doesNotContain(bowl)
                .containsOnly(copies.getFirst().getBundle());
        assertThat(copies).extracting(DiaryEntry::getBundleName).containsOnly("Bowl");
        assertThat(diaryService.copy(List.of(current(a)), DAY.plusDays(2), "Lunch").getFirst().getBundle()).isNull();

        // one of them moved back to lunch leaves it, and the other is left alone: no group
        diaryService.arrange(DAY, "Lunch", List.of(current(a)));
        assertThat(current(a).getBundle()).isNull();
        assertThat(current(b).getBundle()).isNull();

        // a deleted entry leaves its group
        String next = copies.getFirst().getBundle();
        diaryService.remove(List.of(copies.getFirst()));
        assertThat(current(copies.getLast()).getBundle()).isNull();
        assertThat(next).isNotNull();
    }

    @Test
    void anEntryDroppedIntoAGroupJoinsItInItsPlace() throws Exception {
        login();
        Food rice = food("rice");
        Food curry = food("curry");
        Food raita = food("raita");
        DiaryEntry a = diaryService.log(DAY, rice, 100, null, "Lunch");
        DiaryEntry b = diaryService.log(DAY, curry, 200, null, "Lunch");
        DiaryEntry c = diaryService.log(DAY, raita, 50, null, "Dinner");
        String bowl = diaryService.bundle(List.of(a, b), "Bowl");

        // the raita dragged from dinner between the rice and the curry
        diaryService.arrange(DAY, "Lunch", List.of(current(a), c, current(b)), bowl, List.of(c));
        assertThat(names(meal(DAY, "Lunch"))).containsExactly(rice.getName(), raita.getName(), curry.getName());
        assertThat(meal(DAY, "Lunch")).allSatisfy(entry -> {
            assertThat(entry.getBundle()).isEqualTo(bowl);
            assertThat(entry.getBundleName()).isEqualTo("Bowl");
        });
        assertThat(meal(DAY, "Dinner")).isEmpty();

        // a group not in the meal takes nothing
        DiaryEntry d = diaryService.log(DAY, food("tea"), 200, null, "Snacks");
        assertThatThrownBy(() -> diaryService.arrange(DAY, "Snacks", List.of(d), bowl, List.of(d)))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
