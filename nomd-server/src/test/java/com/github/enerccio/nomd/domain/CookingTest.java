package com.github.enerccio.nomd.domain;

import com.github.enerccio.llm.commons.domain.service.SettingService;
import com.github.enerccio.nomd.domain.collections.BatchStatus;
import com.github.enerccio.nomd.domain.collections.FoodKind;
import com.github.enerccio.nomd.domain.collections.MatchMethod;
import com.github.enerccio.nomd.domain.collections.Nutrient;
import com.github.enerccio.nomd.domain.collections.StapleLevel;
import com.github.enerccio.nomd.domain.collections.StockDateKind;
import com.github.enerccio.nomd.domain.collections.StockMoveKind;
import com.github.enerccio.nomd.domain.collections.StockUnit;
import com.github.enerccio.nomd.domain.collections.StoragePlace;
import com.github.enerccio.nomd.domain.model.Portion;
import com.github.enerccio.nomd.domain.model.impl.Batch;
import com.github.enerccio.nomd.domain.model.impl.DiaryEntry;
import com.github.enerccio.nomd.domain.model.impl.Food;
import com.github.enerccio.nomd.domain.model.impl.RecipeIngredient;
import com.github.enerccio.nomd.domain.model.impl.StockMove;
import com.github.enerccio.nomd.domain.model.impl.StockPlace;
import com.github.enerccio.nomd.domain.model.impl.settings.UserSetting;
import com.github.enerccio.nomd.domain.service.BatchService;
import com.github.enerccio.nomd.domain.service.CookingService;
import com.github.enerccio.nomd.domain.service.CookingService.Cooked;
import com.github.enerccio.nomd.domain.service.CookingService.Line;
import com.github.enerccio.nomd.domain.service.CookingService.Plan;
import com.github.enerccio.nomd.domain.service.CookingService.Request;
import com.github.enerccio.nomd.domain.service.CookingService.StandIn;
import com.github.enerccio.nomd.domain.service.DiaryEntryService;
import com.github.enerccio.nomd.domain.service.FoodEditService;
import com.github.enerccio.nomd.domain.service.FoodService;
import com.github.enerccio.nomd.domain.service.StockAdvisorService;
import com.github.enerccio.nomd.domain.service.StockAdvisorService.Have;
import com.github.enerccio.nomd.domain.service.StockAdvisorService.Ingredient;
import com.github.enerccio.nomd.domain.service.StockAdvisorService.Share;
import com.github.enerccio.nomd.domain.service.StockLinkService;
import com.github.enerccio.nomd.domain.service.StockPlaceService;
import com.github.enerccio.nomd.domain.service.StockService;
import com.github.enerccio.nomd.domain.service.StockService.Lot;
import com.github.enerccio.nomd.domain.service.StockService.NewLot;
import com.github.enerccio.nomd.test.NomdTestBase;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.within;

/** Cooking a recipe from the food at home: what is taken and from where, what is short, storing it, taking it back. */
class CookingTest extends NomdTestBase {

    @Autowired
    private CookingService cookingService;
    @Autowired
    private StockService stockService;
    @Autowired
    private StockAdvisorService advisorService;
    @Autowired
    private StockLinkService linkService;
    @Autowired
    private StockPlaceService placeService;
    @Autowired
    private BatchService batchService;
    @Autowired
    private DiaryEntryService diaryService;
    @Autowired
    private FoodService foodService;
    @Autowired
    private FoodEditService foodEditService;
    @Autowired
    private SettingService settingService;
    @Autowired
    private com.github.enerccio.nomd.domain.service.DataTransferService transferService;

    private LocalDate today() throws Exception {
        return settingService.getOrCreate(UserSetting.class).dayOf(LocalDateTime.now());
    }

    private Food food(String name) throws Exception {
        Food food = new Food();
        food.setName(uniqueName(name));
        food.setPortions(List.of(new Portion("package", "1 package (200 g)", 200.0)));
        food = foodService.save(food);
        foodService.setNutrients(food, Map.of(Nutrient.ENERGY, 100.0), null);
        return food;
    }

    private Food recipe(String name, Object... parts) throws Exception {
        Food recipe = new Food();
        recipe.setName(uniqueName(name));
        recipe.setKind(FoodKind.RECIPE);
        recipe.setPortions(List.of(new Portion("bowl", "1 bowl", null, 4.0)));
        List<RecipeIngredient> ingredients = new ArrayList<>();
        for (int i = 0; i < parts.length; i += 2) {
            RecipeIngredient part = new RecipeIngredient();
            part.setFood((Food) parts[i]);
            part.setAmount(((Number) parts[i + 1]).doubleValue());
            ingredients.add(part);
        }
        return foodEditService.saveRecipe(recipe, ingredients).food();
    }

    private StockPlace fridge() throws Exception {
        return placeService.places().stream().filter(p -> p.getKind() == StoragePlace.FRIDGE).findFirst().orElseThrow();
    }

    private Lot packages(Food food, double count, LocalDate until, StockDateKind kind) throws Exception {
        return stockService.add(NewLot.of(food, StockUnit.PACKAGE, count, null).at(fridge()).until(until, kind));
    }

    private Lot packages(Food food, double count) throws Exception {
        return packages(food, count, null, null);
    }

    private Lot named(String name, StockUnit unit) throws Exception {
        return stockService.add(new NewLot(null, name, null, unit, null, null, null, fridge(), null, null, null, null, null,
                null, null, null, null, null));
    }

    private double left(Lot lot) throws Exception {
        return stockService.lot(lot.item().getUuid()).left();
    }

    private double grams(Food food) throws Exception {
        return stockService.ofFood(food).stream().mapToDouble(lot -> lot.measure() == null ? 0 : lot.measure()).sum();
    }

    private Line line(Plan plan, Food food) {
        return plan.lines().stream().filter(line -> line.ingredient().food().getId().equals(food.getId())).findFirst()
                .orElseThrow();
    }

    private static Request request(Double amount, String portion, Map<String, Double> takes, boolean store) {
        return new Request(null, amount, portion, null, takes, null, List.of(), store);
    }

    @Test
    void whatIsBoughtInWholeGramsLeavesNoRest() throws Exception {
        login();
        Food broccoli = food("broccoli");
        Food saffron = food("saffron");
        Food soup = recipe("soup", broccoli, 166.67, saffron, 0.5);
        Lot bought = stockService.add(NewLot.of(broccoli, StockUnit.GRAMS, 167.0, null).at(fridge()));
        Lot jar = stockService.add(NewLot.of(saffron, StockUnit.GRAMS, 1.0, null).at(fridge()));
        Line line = line(cookingService.plan(soup, 1, today()), broccoli);
        assertThat(line.takes().getFirst().measure()).isCloseTo(167, within(1e-6));
        assertThat(line.last()).isTrue();
        cookingService.cook(soup, Request.of(1, false));
        assertThat(left(bought)).isCloseTo(0, within(1e-6));
        // half a jar is no rest
        assertThat(left(jar)).isCloseTo(0.5, within(1e-6));
    }

    @Test
    void takesTheOpenedLotFirstThenWhatEndsSoonestAndPutsAllOfItBack() throws Exception {
        login();
        Food rice = food("rice");
        Lot late = packages(rice, 2, today().plusDays(90), StockDateKind.BEST_BEFORE);
        Lot soon = packages(rice, 1, today().plusDays(5), StockDateKind.BEST_BEFORE);
        Lot opened = packages(rice, 1, today().plusDays(200), StockDateKind.BEST_BEFORE);
        stockService.take(stockService.open(opened.item(), today()).item(), 0.5);
        Lot spoiled = packages(rice, 1, today().minusDays(1), StockDateKind.USE_BY);
        Food dish = recipe("dish", rice, 350);

        Plan plan = cookingService.plan(dish, 1, null);
        assertThat(line(plan, rice).takes()).extracting(take -> take.lot().item().getUuid())
                .containsExactly(opened.item().getUuid(), soon.item().getUuid(), late.item().getUuid());
        assertThat(line(plan, rice).takes()).extracting(CookingService.Take::measure).containsExactly(100.0, 200.0, 50.0);
        assertThat(line(plan, rice).takes().getLast().amount()).isEqualTo(0.25);
        assertThat(line(plan, rice).last()).isFalse();
        assertThat(line(plan, rice).ingredient().spoiled()).extracting(lot -> lot.item().getUuid())
                .containsExactly(spoiled.item().getUuid());
        assertThat(left(late)).as("a plan takes nothing").isEqualTo(2);

        Cooked cooked = cookingService.cook(dish, Request.of(1, false));
        assertThat(cooked.taken()).hasSize(3);
        assertThat(cooked.storage()).isNull();
        assertThat(left(opened)).isZero();
        assertThat(left(soon)).isZero();
        // one package of the two is opened for the rest
        assertThat(left(late)).isEqualTo(1);
        assertThat(grams(rice)).isEqualTo(350 + 200, within(0.001));
        assertThat(stockService.stock().stream().filter(lot -> lot.item().getOpenedOn() != null)).singleElement()
                .satisfies(lot -> assertThat(lot.left()).isEqualTo(0.75, within(1e-9)));
        assertThat(stockService.moves(soon.item())).extracting(StockMove::getKind)
                .containsExactly(StockMoveKind.COOKED, StockMoveKind.BOUGHT);

        cookingService.undo(cooked.cooking());
        assertThat(left(opened)).isEqualTo(0.5);
        assertThat(left(soon)).isEqualTo(1);
        assertThat(left(late)).isEqualTo(2);
        assertThat(stockService.stock()).hasSize(4);
        assertThat(cookingService.latest(dish, 5)).isEmpty();
        assertThatThrownBy(() -> cookingService.undo(cooked.cooking())).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void anOpeningThatWasUsedSinceStaysWhenTheCookingIsTakenBack() throws Exception {
        login();
        Food milk = food("milk");
        Lot lot = packages(milk, 2);
        Food dish = recipe("dish", milk, 50);
        Cooked cooked = cookingService.cook(dish, Request.of(1, false));
        // the diary eats of the package the cooking opened
        diaryService.add(today(), milk, 100, null, null, null, MatchMethod.MANUAL, false);
        cookingService.undo(cooked.cooking());
        assertThat(left(lot)).isEqualTo(1);
        assertThat(grams(milk)).isEqualTo(300, within(0.001));
    }

    @Test
    void halfDoubleAndPortionsScaleWhatIsTakenAndMissing() throws Exception {
        login();
        Food beans = food("beans");
        packages(beans, 2);
        Food chili = recipe("chili", beans, 400);
        assertThat(cookingService.share(chili, 0.5, null)).isEqualTo(0.5);
        assertThat(cookingService.share(chili, 2.0, "bowl")).isEqualTo(0.5);
        assertThat(cookingService.portions(chili)).extracting(Portion::key).containsExactly("bowl");
        assertThatThrownBy(() -> cookingService.share(chili, 1.0, "cup")).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> cookingService.share(chili, 0.0, null)).isInstanceOf(IllegalArgumentException.class);

        Plan half = cookingService.plan(chili, 0.5, null);
        assertThat(half.weight()).isEqualTo(200);
        assertThat(line(half, beans).takes().getFirst().measure()).isEqualTo(200);
        assertThat(line(cookingService.plan(chili, 1, null), beans).last()).isTrue();
        Ingredient twice = line(cookingService.plan(chili, 2, null), beans).ingredient();
        assertThat(twice.have()).isEqualTo(Have.PARTLY);
        assertThat(twice.lacking()).isEqualTo(400);

        Cooked cooked = cookingService.cook(chili, request(2.0, "bowl", null, false));
        assertThat(cooked.cooking().getShare()).isEqualTo(0.5);
        assertThat(cooked.cooking().getPortion()).isEqualTo("1 bowl");
        assertThat(grams(beans)).isEqualTo(200, within(0.001));
        assertThat(cooked.last()).isEmpty();
        assertThat(cookingService.cook(chili, Request.of(0.5, false)).last()).extracting(Food::getId)
                .containsExactly(beans.getId());
    }

    @Test
    void whatIsShortOrMissingNeverBlocksAndStaplesTakeNothing() throws Exception {
        login();
        Food meat = food("meat");
        Food cream = food("cream");
        Food salt = food("salt");
        packages(meat, 0.6);
        Lot staple = stockService.add(NewLot.of(salt, StockUnit.STAPLE, null, null).at(fridge()));
        Food dish = recipe("dish", meat, 300, cream, 100, salt, 5);

        Plan plan = cookingService.plan(dish, 1, null);
        assertThat(line(plan, meat).ingredient().have()).isEqualTo(Have.PARTLY);
        assertThat(line(plan, meat).ingredient().available()).isEqualTo(120, within(0.001));
        assertThat(line(plan, meat).last()).isTrue();
        assertThat(line(plan, cream).ingredient().have()).isEqualTo(Have.MISSING);
        assertThat(line(plan, salt).ingredient().isStaple()).isTrue();
        assertThat(line(plan, salt).takes()).isEmpty();

        assertThat(advisorService.missing(List.of(new Share(dish, 1), new Share(dish, 0.5)), today()))
                .extracting(one -> one.food().getId(), Ingredient::lacking)
                .containsExactly(org.assertj.core.groups.Tuple.tuple(meat.getId(), 330.0),
                        org.assertj.core.groups.Tuple.tuple(cream.getId(), 150.0));

        Cooked cooked = cookingService.cook(dish, Request.of(1, false));
        assertThat(cooked.taken()).hasSize(1);
        assertThat(grams(meat)).isZero();
        assertThat(stockService.lot(staple.item().getUuid()).item().getLevel()).isEqualTo(StapleLevel.HAVE);
        // on purpose again: there is nothing left to take
        assertThat(cookingService.cook(dish, Request.of(1, false)).taken()).isEmpty();
        assertThat(cookingService.latest(dish, 5)).hasSize(2);
    }

    @Test
    void theUserTakesOfAnotherLotLessOrNothing() throws Exception {
        login();
        Food butter = food("butter");
        Food margarine = food("margarine");
        Lot first = packages(butter, 1, today().plusDays(3), StockDateKind.BEST_BEFORE);
        Lot second = packages(butter, 1, today().plusDays(30), StockDateKind.BEST_BEFORE);
        Lot old = packages(butter, 1, today().minusDays(2), StockDateKind.USE_BY);
        Lot other = packages(margarine, 1);
        Food dish = recipe("dish", butter, 100);

        cookingService.cook(dish, request(null, null, Map.of(second.item().getUuid(), 0.25), false));
        assertThat(left(first)).isEqualTo(1);
        assertThat(grams(butter)).isEqualTo(200 + 150 + 200, within(0.001));
        assertThat(cookingService.cook(dish, request(null, null, Map.of(), false)).taken()).isEmpty();
        // spoiled only when the user picks it, and never more than there is
        cookingService.cook(dish, request(null, null, Map.of(old.item().getUuid(), 5.0, other.item().getUuid(), 0.5),
                false));
        assertThat(left(old)).isZero();
        assertThat(grams(margarine)).isEqualTo(100, within(0.001));
        assertThatThrownBy(() -> cookingService.cook(dish, request(null, null, Map.of("nothing", 1.0), false)))
                .isInstanceOf(IllegalArgumentException.class);
        assertThat(cookingService.latest(dish, 9)).as("a refused one is not kept").hasSize(3);
    }

    @Test
    void theCookedFoodIsStoredAndLoggingItTakesNothingOfTheIngredients() throws Exception {
        login();
        Food lentils = food("lentils");
        packages(lentils, 3);
        Food soup = recipe("soup", lentils, 200);
        // a bowl was eaten and logged before Cooked was pressed
        diaryService.add(today(), soup, 50, null, null, null, MatchMethod.MANUAL, false);
        assertThat(grams(lentils)).isEqualTo(600);

        Cooked cooked = cookingService.cook(soup, Request.of(1, true));
        assertThat(cooked.storage()).isNotNull();
        assertThat(batchService.remaining(cooked.storage())).isEqualTo(150, within(0.001));
        DiaryEntry entry = diaryService.add(today(), soup, 100, null, null, null, MatchMethod.MANUAL, false);
        assertThat(entry.getBatch().getUuid()).isEqualTo(cooked.storage().getUuid());
        assertThat(batchService.remaining(cooked.storage())).isEqualTo(50, within(0.001));
        assertThat(grams(lentils)).as("only the cooking took").isEqualTo(400, within(0.001));

        // more of it is added to what is left
        Cooked again = cookingService.cook(soup, Request.of(0.5, true));
        assertThat(again.storage().getUuid()).isEqualTo(cooked.storage().getUuid());
        assertThat(batchService.remaining(cooked.storage())).isEqualTo(150, within(0.001));
        cookingService.undo(again.cooking());
        assertThat(batchService.remaining(cooked.storage())).isEqualTo(50, within(0.001));
        cookingService.undo(cooked.cooking());
        assertThat(batchService.storage(soup)).isNull();
        assertThat(grams(lentils)).isEqualTo(600, within(0.001));
        assertThat(diaryService.find(entry.getId()).isDeleted()).isFalse();
    }

    @Test
    void aStorageMadeByHandStaysAndOnePastItsDayIsClosedForTheNewOne() throws Exception {
        login();
        Food lentils = food("lentils");
        Food soup = recipe("soup", lentils, 200);
        Batch old = batchService.store(soup, today().minusDays(9));
        Cooked added = cookingService.cook(soup, Request.of(1, true));
        assertThat(added.storage().getUuid()).isEqualTo(old.getUuid());
        assertThat(batchService.remaining(old)).isEqualTo(400);
        // weighing says what is there now, whatever was cooked before
        batchService.weigh(old, 120, false, null);
        assertThat(batchService.remaining(old)).isEqualTo(120);
        cookingService.undo(added.cooking());
        assertThat(batchService.storage(soup).getUuid()).isEqualTo(old.getUuid());
        assertThat(batchService.remaining(old)).isEqualTo(120);

        batchService.change(old, null, null, null, 3);
        Cooked fresh = cookingService.cook(soup, Request.of(1, true));
        assertThat(fresh.storage().getUuid()).isNotEqualTo(old.getUuid());
        assertThat(batchService.find(old.getId()).getStatus()).isEqualTo(BatchStatus.DISCARDED);
        cookingService.undo(fresh.cooking());
        assertThat(batchService.storage(soup).getUuid()).isEqualTo(old.getUuid());
    }

    @Test
    void aRecipeInARecipeIsItsStoredRestElseItsIngredients() throws Exception {
        login();
        Food bones = food("bones");
        Food noodles = food("noodles");
        packages(bones, 5);
        packages(noodles, 5);
        Food broth = recipe("broth", bones, 400);
        Food ramen = recipe("ramen", broth, 200, noodles, 100);

        Plan raw = cookingService.plan(ramen, 1, null);
        assertThat(line(raw, bones).takes().getFirst().measure()).isEqualTo(200, within(0.001));

        Batch pot = batchService.store(broth, null);
        Plan stored = cookingService.plan(ramen, 1, null);
        assertThat(line(stored, broth).leftover()).isEqualTo(200);
        assertThat(stored.lines()).hasSize(2);
        Cooked cooked = cookingService.cook(ramen, Request.of(1, false));
        assertThat(batchService.remaining(pot)).isEqualTo(200);
        assertThat(grams(bones)).isEqualTo(1000);
        assertThat(grams(noodles)).isEqualTo(900, within(0.001));
        cookingService.undo(cooked.cooking());
        assertThat(batchService.remaining(pot)).isEqualTo(400);

        // three times as much is more than the pot has: its ingredients
        assertThat(line(cookingService.plan(ramen, 3, null), bones).takes().getFirst().measure())
                .isEqualTo(600, within(0.001));
    }

    @Test
    void aRequestSentAgainCooksOnceAlsoWhenItWasTakenBack() throws Exception {
        login();
        Food rice = food("rice");
        packages(rice, 3);
        Food dish = recipe("dish", rice, 100);
        Request request = new Request("phone-" + uniqueName("k"), 1.0, null, null, null, null, List.of(), true);
        Cooked first = cookingService.cook(dish, request);
        Cooked again = cookingService.cook(dish, request);
        assertThat(again.cooking().getUuid()).isEqualTo(first.cooking().getUuid());
        assertThat(again.taken()).hasSize(1);
        assertThat(grams(rice)).isEqualTo(500, within(0.001));
        cookingService.undo(first.cooking());
        assertThat(cookingService.cook(dish, request).taken()).isEmpty();
        assertThat(grams(rice)).isEqualTo(600, within(0.001));
        assertThat(batchService.storage(dish)).isNull();
    }

    @Test
    void whatStandsForAnIngredientIsRememberedTakenAndForgotten() throws Exception {
        login();
        Food breast = food("chicken breast, raw");
        Food shops = food("Farm chicken");
        packages(shops, 3);
        Food dish = recipe("dish", breast, 300);
        assertThat(line(cookingService.plan(dish, 1, null), breast).ingredient().have()).isEqualTo(Have.MISSING);

        Lot lot = stockService.ofFood(shops).getFirst();
        cookingService.cook(dish, new Request(null, 0.5, null, null, Map.of(lot.item().getUuid(), 0.75), null,
                List.of(new StandIn(breast, shops)), false));
        Line line = line(cookingService.plan(dish, 1, null), breast);
        assertThat(line.ingredient().have()).isEqualTo(Have.HAVE);
        assertThat(line.ingredient().standsFor().getId()).isEqualTo(shops.getId());
        assertThat(advisorService.cookable(today())).singleElement()
                .satisfies(match -> assertThat(match.count(Have.HAVE)).isEqualTo(1));

        // a little of the food itself goes first, the rest is what stands for it
        packages(breast, 0.5);
        Line both = line(cookingService.plan(dish, 1, null), breast);
        assertThat(both.takes()).extracting(CookingService.Take::measure).containsExactly(100.0, 50.0, 150.0);

        assertThat(linkService.links()).isEmpty();
        linkService.forget(linkService.standInLinks().getFirst().getUuid());
        assertThat(line(cookingService.plan(dish, 1, null), breast).ingredient().have()).isEqualTo(Have.PARTLY);
    }

    @Test
    void replacingAFoodKeepsWhatStandsForWhat() throws Exception {
        login();
        Food named = food("butter");
        Food into = food("butter, unsalted");
        Food home = food("margarine");
        Food homeInto = food("margarine, light");
        packages(home, 1);
        linkService.standFor(named, home);
        linkService.standFor(into, home);
        foodEditService.merge(named, into);
        foodEditService.merge(home, homeInto);
        assertThat(linkService.standInLinks()).singleElement().satisfies(link -> {
            assertThat(link.getText()).isEqualTo(into.getUuid());
            assertThat(link.getFood().getId()).isEqualTo(homeInto.getId());
        });
        assertThat(line(cookingService.plan(recipe("dish", into, 100), 1, null), into).takes()).hasSize(1);
        // the food it stands for is the food itself now
        foodEditService.merge(into, homeInto);
        assertThat(linkService.standIns()).isEmpty();
    }

    @Test
    void aLotThatIsOnlyANameIsFoundByItsWords() throws Exception {
        login();
        Food oil = food("Oil, olive, extra virgin");
        Food vinegar = food("Vinegar");
        Lot staple = named("Olive oil", StockUnit.STAPLE);
        Food dish = recipe("dish", oil, 20, vinegar, 10);
        Plan plan = cookingService.plan(dish, 1, null);
        assertThat(line(plan, oil).ingredient().have()).isEqualTo(Have.MISSING);
        assertThat(line(plan, oil).ingredient().named()).extracting(lot -> lot.item().getUuid())
                .containsExactly(staple.item().getUuid());
        assertThat(line(plan, vinegar).ingredient().named()).isEmpty();
        stockService.change(staple.item(), oil, null, null, null, null, null);
        assertThat(line(cookingService.plan(dish, 1, null), oil).ingredient().have()).isEqualTo(Have.HAVE);
    }

    @Test
    void onlyTheUsersOwnRecipesLotsAndCookings() throws Exception {
        login();
        Food rice = food("rice");
        Lot lot = packages(rice, 2);
        Food dish = recipe("dish", rice, 100);
        Batch pot = batchService.store(dish, null);
        Cooked cooked = cookingService.cook(dish, Request.of(1, false));

        login();
        Food own = recipe("own", food("beans"), 100);
        assertThatThrownBy(() -> cookingService.plan(dish, 1, null)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> cookingService.cook(dish, Request.of(1, false)))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> cookingService.cook(own, request(null, null, Map.of(lot.item().getUuid(), 1.0), false)))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> cookingService.cook(own, new Request(null, null, null, null, Map.of(),
                Map.of(pot.getUuid(), 10.0), null, false))).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> cookingService.undo(cooked.cooking())).isInstanceOf(IllegalArgumentException.class);
        assertThat(cookingService.latest(dish, 5)).isEmpty();
        assertThatThrownBy(() -> cookingService.cook(own, new Request(null, null, null, today().plusDays(1), null, null,
                null, false))).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void theDataFileHasWhatWasCookedAndWhatStandsForWhat() throws Exception {
        login();
        Food rice = food("rice");
        Food butter = food("butter");
        Food margarine = food("margarine");
        packages(rice, 3);
        packages(margarine, 1);
        linkService.standFor(butter, margarine);
        Food dish = recipe("dish", rice, 100, butter, 50);
        cookingService.cook(dish, Request.of(1, false));
        double rest = grams(rice);
        assertThat(rest).isEqualTo(500, within(0.001));
        String json = transferService.exportData();
        // again into the same account: nothing changes
        transferService.importData(json);
        assertThat(grams(rice)).isEqualTo(rest, within(0.001));
        assertThat(cookingService.latest(dish, 5)).hasSize(1);
        assertThat(linkService.standInLinks()).hasSize(1);

        login();
        assertThat(transferService.importData(json).warnings()).isEmpty();
        assertThat(linkService.standInLinks()).singleElement()
                .satisfies(link -> assertThat(link.getFood().getName()).isEqualTo(margarine.getName()));
        Food own = foodService.findOwnCandidates(dish.getName(), 5).stream().filter(food -> food.getName().equals(dish.getName())).findFirst()
                .orElseThrow();
        assertThat(cookingService.plan(own, 1, null).lines()).allSatisfy(one ->
                assertThat(one.ingredient().have()).isEqualTo(Have.HAVE));
        Cooked cooked = cookingService.of(cookingService.latest(own, 5).getFirst());
        assertThat(cooked.taken()).hasSize(2);
        double before = stockService.stock().stream().mapToDouble(Lot::left).sum();
        cookingService.undo(cooked.cooking());
        assertThat(stockService.stock().stream().mapToDouble(Lot::left).sum()).isEqualTo(before + 0.75, within(1e-9));
    }
}
