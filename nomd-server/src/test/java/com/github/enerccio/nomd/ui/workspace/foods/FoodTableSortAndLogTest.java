package com.github.enerccio.nomd.ui.workspace.foods;

import com.github.enerccio.llm.commons.domain.service.SettingService;
import com.github.enerccio.llm.commons.test.PlatformUITestBase;
import com.github.enerccio.nomd.domain.collections.FoodKind;
import com.github.enerccio.nomd.domain.model.impl.Food;
import com.github.enerccio.nomd.ui.workspace.parts.FoodsPart;
import com.github.enerccio.nomd.domain.model.impl.settings.UserSetting;
import com.github.enerccio.nomd.domain.service.FoodService;
import com.github.enerccio.nomd.ui.workspace.diary.DiaryDayMemory;
import com.github.enerccio.nomd.ui.workspace.diary.DiaryEntryDialog;
import com.vaadin.flow.component.UI;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.grid.Grid;
import com.vaadin.flow.component.grid.GridSortOrder;
import com.vaadin.flow.data.provider.SortDirection;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

import static com.github.mvysny.kaributesting.v10.LocatorJ._click;
import static com.github.mvysny.kaributesting.v10.LocatorJ._find;
import static com.github.mvysny.kaributesting.v10.LocatorJ._get;
import static org.assertj.core.api.Assertions.assertThat;

/** A food table keeps the sort the user picked; a food is logged from its page on the day the diary is on. */
class FoodTableSortAndLogTest extends PlatformUITestBase {

    @Autowired
    private SettingService settingService;

    @Autowired
    private FoodService foodService;

    @SuppressWarnings("unchecked")
    private static Grid<Food> grid(FoodListView view) throws Exception {
        Field field = FoodListView.class.getDeclaredField("grid");
        field.setAccessible(true);
        return (Grid<Food>) field.get(view);
    }

    @Test
    void aTableKeepsItsSort() throws Exception {
        login();
        FoodListView recipes = new FoodListView(FoodSection.RECIPES);
        UI.getCurrent().add(recipes.create());
        Grid<Food> grid = grid(recipes);
        assertThat(grid.getSortOrder()).isEmpty();

        // the user sorts by energy, highest first (what a click on the header does)
        Method save = FoodListView.class.getDeclaredMethod("saveSort", List.class);
        save.setAccessible(true);
        save.invoke(recipes, List.of(new GridSortOrder<>(grid.getColumnByKey(FoodListView.SORT_ENERGY),
                SortDirection.DESCENDING)));
        assertThat(settingService.getOrCreate(UserSetting.class).getFoodSort(FoodSection.RECIPES.getId()))
                .isEqualTo("energy:desc");

        // the table opened again is sorted so; another table is not
        FoodListView again = new FoodListView(FoodSection.RECIPES);
        UI.getCurrent().add(again.create());
        assertThat(grid(again).getSortOrder()).singleElement().satisfies(order -> {
            assertThat(order.getSorted().getKey()).isEqualTo(FoodListView.SORT_ENERGY);
            assertThat(order.getDirection()).isEqualTo(SortDirection.DESCENDING);
        });
        FoodListView custom = new FoodListView(FoodSection.CUSTOM_FOODS);
        UI.getCurrent().add(custom.create());
        assertThat(grid(custom).getSortOrder()).isEmpty();

        // no sort: its own order again
        save.invoke(again, List.of());
        assertThat(settingService.getOrCreate(UserSetting.class).getFoodSort(FoodSection.RECIPES.getId())).isNull();
    }

    @Test
    void theDiaryRemembersItsDayAndAFoodIsLoggedThere() throws Exception {
        login();
        LocalDate today = settingService.getOrCreate(UserSetting.class).dayOf(LocalDateTime.now());
        // left on today: it follows today
        DiaryDayMemory.set(today.minusDays(1), today.minusDays(1));
        assertThat(DiaryDayMemory.get(today)).isEqualTo(today);
        // left on tomorrow, to log ahead
        DiaryDayMemory.set(today.plusDays(1), today);
        assertThat(DiaryDayMemory.get(today)).isEqualTo(today.plusDays(1));

        Food food = new Food();
        food.setName(uniqueName("oats"));
        food = foodService.save(food);
        FoodListView list = new FoodListView(FoodSection.CUSTOM_FOODS);
        UI.getCurrent().add(list.create());
        list.open(food);
        _click(_get(Button.class, spec -> spec.withText("Log")));
        DiaryEntryDialog dialog = _get(DiaryEntryDialog.class);
        assertThat(dialog.getHeaderTitle()).contains(String.valueOf(today.plusDays(1).getDayOfMonth()));
        assertThat(_find(dialog, com.vaadin.flow.component.combobox.ComboBox.class).getFirst().getValue()).isEqualTo(food);
    }

    private static Object field(Object owner, Class<?> type, String name) throws Exception {
        Field field = type.getDeclaredField(name);
        field.setAccessible(true);
        return field.get(owner);
    }

    /** The food shown on its page in the section, {@code null} when the section shows its list. */
    @SuppressWarnings("unchecked")
    private static Food shownIn(FoodsPart foods, FoodSection section) throws Exception {
        Map<FoodSection, FoodListView> views = (Map<FoodSection, FoodListView>) field(foods, FoodsPart.class, "views");
        Object item = field(views.get(section), FoodListView.class, "itemView");
        return item == null ? null : (Food) field(item, FoodItemView.class, "food");
    }

    @Test
    void theDiaryOpensAFoodOrARecipeInItsSection() throws Exception {
        login();
        Food food = new Food();
        food.setName(uniqueName("rye bread"));
        food = foodService.save(food);
        Food recipe = new Food();
        recipe.setName(uniqueName("bean stew"));
        recipe.setKind(FoodKind.RECIPE);
        recipe = foodService.save(recipe);

        FoodsPart foods = new FoodsPart(null);
        UI.getCurrent().add(foods.create());
        foods.open(food);
        assertThat(shownIn(foods, FoodSection.CUSTOM_FOODS)).isEqualTo(food);
        assertThat(shownIn(foods, FoodSection.RECIPES)).isNull();
        foods.open(recipe);
        assertThat(shownIn(foods, FoodSection.RECIPES)).isEqualTo(recipe);
    }
}
