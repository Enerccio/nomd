package com.github.enerccio.nomd.ui.workspace.parts;

import com.github.enerccio.llm.commons.test.PlatformUITestBase;
import com.github.enerccio.nomd.domain.collections.FoodKind;
import com.github.enerccio.nomd.domain.collections.Nutrient;
import com.github.enerccio.nomd.domain.model.impl.Food;
import com.github.enerccio.nomd.domain.model.impl.RecipeIngredient;
import com.github.enerccio.nomd.domain.service.DiaryEntryService;
import com.github.enerccio.nomd.domain.service.FoodService;
import com.github.enerccio.nomd.ui.NomdCssStyles;
import com.github.enerccio.nomd.domain.label.LabelTemplates;
import com.github.enerccio.nomd.ui.components.food.NutrientDetails;
import com.github.enerccio.nomd.ui.components.food.NutritionLabel;
import com.github.enerccio.nomd.ui.workspace.diary.DiaryTable;
import com.github.enerccio.nomd.ui.workspace.diary.LlmExportDialog;
import com.github.enerccio.nomd.ui.workspace.diary.NutrientSourcesDialog;
import com.vaadin.flow.component.ClickEvent;
import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.ComponentUtil;
import com.vaadin.flow.component.HasStyle;
import com.vaadin.flow.component.UI;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

/** Where a nutrient of the diary comes from: the foods of the day by their share, a recipe opened into its ingredients. */
class NutrientSourcesUITest extends PlatformUITestBase {

    private static final LocalDate DAY = LocalDate.of(2026, 6, 8);

    @Autowired
    private FoodService foodService;

    @Autowired
    private DiaryEntryService diaryService;

    private Food food(String name, Map<Nutrient, Double> values) throws Exception {
        Food food = new Food();
        food.setName(uniqueName(name));
        food = foodService.save(food);
        foodService.setNutrients(food, values, null);
        return food;
    }

    private static RecipeIngredient ingredient(Food food, double grams) {
        RecipeIngredient ingredient = new RecipeIngredient();
        ingredient.setFood(food);
        ingredient.setAmount(grams);
        return ingredient;
    }

    @Test
    void theFoodsOfTheDayAreListedByTheirShareWithARecipesIngredients() throws Exception {
        login();
        // calcium per 100 g: cheese 100, kale 20, the bread has none known
        Food cheese = food("cheese", Map.of(Nutrient.ENERGY, 350.0, Nutrient.CALCIUM, 100.0));
        Food kale = food("kale", Map.of(Nutrient.ENERGY, 40.0, Nutrient.CALCIUM, 20.0));
        Food bread = food("bread", Map.of(Nutrient.ENERGY, 250.0));
        Food gratin = new Food();
        gratin.setName(uniqueName("gratin"));
        gratin.setKind(FoodKind.RECIPE);
        gratin = foodService.setIngredients(gratin, List.of(ingredient(cheese, 100), ingredient(kale, 100),
                ingredient(bread, 100)));
        gratin = foodService.computeRecipe(foodService.save(gratin));
        diaryService.log(DAY, gratin, 100, null, null);
        diaryService.log(DAY, kale, 150, null, null);
        diaryService.log(DAY, bread, 50, null, null);
        DiaryTable table = new DiaryTable().create();
        UI.getCurrent().add(table);
        table.show(DAY, false, List.of(), false, diaryService.findDay(DAY), List.of(), List.of(), List.of());

        NutrientSourcesDialog dialog = new NutrientSourcesDialog(Nutrient.CALCIUM, table.getRoots(), "Whole day");
        List<NutrientSourcesDialog.Source> sources = dialog.sourcesForTest();
        // 100 g of the gratin (40 mg per 100 g), then 150 g of kale (30 mg); the bread is counted as unknown
        assertThat(sources).extracting(NutrientSourcesDialog.Source::name)
                .containsExactly(gratin.getName(), kale.getName());
        assertThat(sources.get(0).value()).isCloseTo(40.0, within(1e-9));
        assertThat(sources.get(1).value()).isCloseTo(30.0, within(1e-9));
        assertThat(dialog.totalForTest()).isCloseTo(70.0, within(1e-9));
        assertThat(dialog.unknownForTest()).startsWith("1 ");
        // the gratin opens into its ingredients in the share eaten (a third each), the largest first, the bread without
        // a value last; they account for all of it
        List<NutrientSourcesDialog.Source> ingredients = sources.get(0).children();
        assertThat(ingredients).extracting(NutrientSourcesDialog.Source::name)
                .containsExactly(cheese.getName(), kale.getName(), bread.getName());
        assertThat(ingredients.get(0).value()).isCloseTo(100 / 3.0, within(1e-9));
        assertThat(ingredients.get(1).value()).isCloseTo(20 / 3.0, within(1e-9));
        assertThat(ingredients.get(2).value()).isNull();

        // a nutrient no food has: an empty list
        NutrientSourcesDialog none = new NutrientSourcesDialog(Nutrient.IODINE, table.getRoots(), "Whole day");
        assertThat(none.sourcesForTest()).isEmpty();
        assertThat(none.unknownForTest()).startsWith("3 ");
    }

    @Test
    void theExportForAnLlmListsEveryFoodWithItsIngredientsAndAllNutrients() throws Exception {
        login();
        Food cheese = food("cheese", Map.of(Nutrient.ENERGY, 350.0, Nutrient.CALCIUM, 100.0, Nutrient.VITAMIN_B12,
                1.5));
        Food kale = food("kale", Map.of(Nutrient.ENERGY, 40.0, Nutrient.CALCIUM, 20.0));
        Food gratin = new Food();
        gratin.setName(uniqueName("gratin"));
        gratin.setKind(FoodKind.RECIPE);
        gratin = foodService.setIngredients(gratin, List.of(ingredient(cheese, 100), ingredient(kale, 100)));
        gratin = foodService.computeRecipe(foodService.save(gratin));
        LocalDate day = DAY.plusDays(1);
        diaryService.log(day, gratin, 100, null, null);
        diaryService.log(day, kale, 150, null, null);
        DiaryTable table = new DiaryTable().create();
        UI.getCurrent().add(table);
        table.show(day, false, List.of(), false, diaryService.findDay(day), List.of(), List.of(), List.of());

        String text = new LlmExportDialog(day, table.getRoots(), "Whole day").getText();

        // the recipe and under it its ingredients in the share eaten (half each), each with all its nutrients
        String gratinPart = text.substring(text.indexOf(gratin.getName()));
        assertThat(gratinPart).contains("#### " + cheese.getName()).contains("B12 (Cobalamin): 0.75 µg")
                .contains("Calcium: 50 mg").contains("#### " + kale.getName()).contains("Calcium: 10 mg");
        // the total: the gratin's 60 mg of calcium and the kale's 30
        assertThat(text.substring(text.indexOf("## Total"))).contains("Calcium: 90 mg");
        assertThat(LlmExportDialog.number(1234.56)).isEqualTo("1235");
        assertThat(LlmExportDialog.number(0.001234)).isEqualTo("0.00123");
    }

    @Test
    void aDoubleClickOnANutrientsLineOpensIt() throws Exception {
        login();
        Map<Nutrient, Double> values = new EnumMap<>(Nutrient.class);
        values.put(Nutrient.CALCIUM, 120.0);
        NutrientDetails details = new NutrientDetails(false, values).create();
        List<Nutrient> opened = new ArrayList<>();
        details.setOnOpen(opened::add);
        UI.getCurrent().add(details);
        details.show(Set.of(), 1, "Whole day");

        Component line = walk(details).filter(c -> c instanceof HasStyle style
                && style.hasClassName(NomdCssStyles.NUTRIENT_DETAILS_OPENS)).findFirst().orElseThrow();
        ComponentUtil.fireEvent(line, new ClickEvent<>(line, true, 0, 0, 0, 0, 1, 0, false, false, false, false));
        assertThat(opened).isEmpty();
        ComponentUtil.fireEvent(line, new ClickEvent<>(line, true, 0, 0, 0, 0, 2, 0, false, false, false, false));
        assertThat(opened).containsExactly(Nutrient.CALCIUM);
    }

    @Test
    void aDoubleClickOnALineOfTheNutritionLabelOpensItsNutrient() throws Exception {
        login();
        Map<Nutrient, Double> values = new EnumMap<>(Nutrient.class);
        values.put(Nutrient.ENERGY, 250.0);
        values.put(Nutrient.PROTEIN, 12.0);
        values.put(Nutrient.SODIUM, 400.0);
        NutritionLabel label = new NutritionLabel();
        List<Nutrient> opened = new ArrayList<>();
        label.setOnOpen(opened::add);
        UI.getCurrent().add(label);
        label.show(LabelTemplates.defaultOf(LabelTemplates.EUROPE), values, 1, "Whole day");

        List<Component> lines = walk(label).filter(c -> c instanceof HasStyle style
                && style.hasClassName(NomdCssStyles.NUTRIENT_DETAILS_OPENS)).toList();
        for (Component line : lines) {
            ComponentUtil.fireEvent(line, new ClickEvent<>(line, true, 0, 0, 0, 0, 2, 0, false, false, false, false));
        }
        // every line of the label opens, salt as sodium
        assertThat(opened).contains(Nutrient.ENERGY, Nutrient.PROTEIN, Nutrient.FAT, Nutrient.CARBS, Nutrient.SODIUM)
                .hasSize(lines.size());
    }

    private static Stream<Component> walk(Component root) {
        return Stream.concat(Stream.of(root), root.getChildren().flatMap(NutrientSourcesUITest::walk));
    }
}
