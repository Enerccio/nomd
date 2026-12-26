package com.github.enerccio.nomd.domain;

import com.github.enerccio.llm.commons.domain.service.SettingService;
import com.github.enerccio.nomd.domain.collections.FoodKind;
import com.github.enerccio.nomd.domain.collections.MatchMethod;
import com.github.enerccio.nomd.domain.collections.Nutrient;
import com.github.enerccio.nomd.domain.collections.ShoppingItemOrigin;
import com.github.enerccio.nomd.domain.collections.StapleLevel;
import com.github.enerccio.nomd.domain.collections.StockDateKind;
import com.github.enerccio.nomd.domain.collections.StockUnit;
import com.github.enerccio.nomd.domain.collections.StoragePlace;
import com.github.enerccio.nomd.domain.model.Portion;
import com.github.enerccio.nomd.domain.model.impl.DiaryEntry;
import com.github.enerccio.nomd.domain.model.impl.Food;
import com.github.enerccio.nomd.domain.model.impl.PlannedRecipe;
import com.github.enerccio.nomd.domain.model.impl.RecipeIngredient;
import com.github.enerccio.nomd.domain.model.impl.ShoppingItem;
import com.github.enerccio.nomd.domain.model.impl.ShoppingTrip;
import com.github.enerccio.nomd.domain.model.impl.StockPlace;
import com.github.enerccio.nomd.domain.model.impl.settings.UserSetting;
import com.github.enerccio.nomd.domain.service.CookingService;
import com.github.enerccio.nomd.domain.service.DataTransferService;
import com.github.enerccio.nomd.domain.service.DiaryEntryService;
import com.github.enerccio.nomd.domain.service.FoodEditService;
import com.github.enerccio.nomd.domain.service.FoodService;
import com.github.enerccio.nomd.domain.service.RecipePlanService;
import com.github.enerccio.nomd.domain.service.RecipePlanService.Reservation;
import com.github.enerccio.nomd.domain.service.RecipePlanService.Wish;
import com.github.enerccio.nomd.domain.service.ShoppingListService;
import com.github.enerccio.nomd.domain.service.ShoppingListService.NewItem;
import com.github.enerccio.nomd.domain.service.ShoppingListService.Row;
import com.github.enerccio.nomd.domain.service.ShoppingListService.Tick;
import com.github.enerccio.nomd.domain.service.ShoppingTripService;
import com.github.enerccio.nomd.domain.service.StockAdvisorService;
import com.github.enerccio.nomd.domain.service.StockLinkService;
import com.github.enerccio.nomd.domain.service.StockPlaceService;
import com.github.enerccio.nomd.domain.service.StockScanService;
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
import java.util.concurrent.ThreadLocalRandom;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;
import static org.assertj.core.api.Assertions.within;

/** The recipes planned to cook, what they reserve, and the shopping list that follows them and is ticked in the shop. */
class ShoppingListTest extends NomdTestBase {

    @Autowired
    private RecipePlanService planService;
    @Autowired
    private ShoppingListService listService;
    @Autowired
    private ShoppingTripService tripService;
    @Autowired
    private StockScanService scanService;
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
    private DiaryEntryService diaryService;
    @Autowired
    private FoodService foodService;
    @Autowired
    private FoodEditService foodEditService;
    @Autowired
    private SettingService settingService;
    @Autowired
    private DataTransferService transferService;

    private LocalDate today() throws Exception {
        return settingService.getOrCreate(UserSetting.class).dayOf(LocalDateTime.now());
    }

    private static String barcode() {
        String digits = "99" + ThreadLocalRandom.current().nextLong(1_000_000_000L, 9_999_999_999L);
        int sum = 0;
        for (int i = 0; i < digits.length(); i++) {
            sum += (digits.charAt(i) - '0') * (i % 2 == 0 ? 1 : 3);
        }
        return digits + (10 - sum % 10) % 10;
    }

    /** A food sold in packages of 200 g. */
    private Food food(String name) throws Exception {
        return food(name, List.of(new Portion("package", "1 package (200 g)", 200.0)));
    }

    private Food food(String name, List<Portion> portions) throws Exception {
        Food food = new Food();
        food.setName(uniqueName(name));
        food.setPortions(portions);
        food.setBarcodes(List.of(barcode()));
        food = foodService.save(food);
        foodService.setNutrients(food, Map.of(Nutrient.ENERGY, 100.0), null);
        return food;
    }

    private Food recipe(String name, Object... parts) throws Exception {
        Food recipe = new Food();
        recipe.setName(uniqueName(name));
        recipe.setKind(FoodKind.RECIPE);
        recipe.setPortions(List.of(new Portion("bowl", "1 bowl", null, 4.0)));
        return foodEditService.saveRecipe(recipe, ingredients(parts)).food();
    }

    private static List<RecipeIngredient> ingredients(Object... parts) {
        List<RecipeIngredient> ingredients = new ArrayList<>();
        for (int i = 0; i < parts.length; i += 2) {
            RecipeIngredient part = new RecipeIngredient();
            part.setFood((Food) parts[i]);
            part.setAmount(((Number) parts[i + 1]).doubleValue());
            ingredients.add(part);
        }
        return ingredients;
    }

    private StockPlace fridge() throws Exception {
        return placeService.places().stream().filter(p -> p.getKind() == StoragePlace.FRIDGE).findFirst().orElseThrow();
    }

    private Lot packages(Food food, double count) throws Exception {
        return stockService.add(NewLot.of(food, StockUnit.PACKAGE, count, null).at(fridge()));
    }

    private PlannedRecipe plan(Food recipe, double amount, LocalDate day) throws Exception {
        return planService.plan(recipe, new Wish(amount, null, day, true), null);
    }

    private double grams(Food food) throws Exception {
        return stockService.ofFood(food).stream().mapToDouble(lot -> lot.measure() == null ? 0 : lot.measure()).sum();
    }

    private Row row(Food food) throws Exception {
        List<Row> rows = listService.rows().stream().filter(row -> row.item().getFood() != null
                && row.item().getFood().getId().equals(food.getId())).toList();
        assertThat(rows).hasSizeLessThanOrEqualTo(1);
        return rows.isEmpty() ? null : rows.getFirst();
    }

    private Row row(String text) throws Exception {
        return listService.rows().stream().filter(row -> row.item().getFood() == null && row.item().getText().equals(text))
                .findFirst().orElse(null);
    }

    private double kcal(LocalDate day) throws Exception {
        return diaryService.findDay(day).size();
    }

    // --- planned recipes ---

    @Test
    void plansReserveOneAfterAnotherAndBlockNothing() throws Exception {
        login();
        Food rice = food("rice");
        Lot lot = packages(rice, 3);
        Food dish = recipe("dish", rice, 400);
        Food other = recipe("other", rice, 300);
        PlannedRecipe later = plan(other, 1, today().plusDays(2));
        PlannedRecipe first = plan(dish, 1, today().plusDays(1));
        assertThat(kcal(today().plusDays(1))).as("a plan to cook is not in the diary").isZero();
        assertThat(grams(rice)).as("nothing is taken").isEqualTo(600);

        List<Reservation> reserved = planService.reservations().get(lot.item().getUuid());
        assertThat(reserved).extracting(one -> one.by().planned().getUuid(), Reservation::amount)
                .containsExactly(tuple(first.getUuid(), 2.0), tuple(later.getUuid(), 1.0));
        assertThat(planService.missing().get(first.getUuid())).isEmpty();
        assertThat(planService.missing().get(later.getUuid())).singleElement()
                .satisfies(one -> assertThat(one.lacking()).isEqualTo(100, within(1e-6)));
        // the other recipes see what is spoken for, and still may use it
        Food third = recipe("third", rice, 500);
        StockAdvisorService.RecipeMatch match = advisorService.cookable(today()).stream()
                .filter(one -> one.recipe().getId().equals(third.getId())).findFirst().orElseThrow();
        assertThat(match.held()).extracting(one -> one.food().getId()).contains(dish.getId());
        assertThat(cookingService.cook(third, CookingService.Request.of(1, false)).taken()).isNotEmpty();
        assertThat(grams(rice)).isEqualTo(100, within(1e-6));

        // the later one comes first now
        planService.change(later, new Wish(1.0, null, today(), true));
        assertThat(planService.open()).extracting(PlannedRecipe::getUuid).containsExactly(later.getUuid(), first.getUuid());
        planService.cancel(later);
        assertThat(planService.reservations().values()).singleElement().satisfies(all ->
                assertThat(all).extracting(one -> one.by().planned().getUuid()).containsExactly(first.getUuid()));
        planService.cancel(first);
        assertThat(planService.reservations()).isEmpty();
        assertThat(planService.open()).isEmpty();
    }

    @Test
    void whatIsPlannedToBeEatenIsSpokenForToo() throws Exception {
        login();
        Food yogurt = food("yogurt");
        Lot lot = packages(yogurt, 2);
        DiaryEntry entry = diaryService.add(today().plusDays(1), yogurt, 200, null, null, null, MatchMethod.MANUAL, true);
        Food dish = recipe("dish", yogurt, 400);
        plan(dish, 1, today().plusDays(1));
        assertThat(planService.reservations().get(lot.item().getUuid())).extracting(one -> one.by().planned() == null,
                Reservation::amount).containsExactly(tuple(true, 1.0), tuple(false, 1.0));
        assertThat(row(yogurt).item().getAmount()).isEqualTo(1);
        diaryService.delete(entry, false);
        assertThat(row(yogurt)).isNull();
    }

    @Test
    void cookedInOneTapWithThePlansAmountOnceAndUndoPlansItAgain() throws Exception {
        login();
        Food rice = food("rice");
        packages(rice, 3);
        Food dish = recipe("dish", rice, 400);
        PlannedRecipe planned = planService.plan(dish, new Wish(2.0, "bowl", today().plusDays(3), true), "p1");
        assertThat(planService.plan(dish, new Wish(1.0, null, null, true), "p1").getUuid()).isEqualTo(planned.getUuid());
        assertThat(planService.share(planned)).isEqualTo(0.5);
        CookingService.Cooked cooked = planService.cooked(planned, "c1", null);
        assertThat(planService.cooked(planned, "c1", null).cooking().getId()).isEqualTo(cooked.cooking().getId());
        assertThat(planService.cooked(planned, "c2", null).cooking().getId()).isEqualTo(cooked.cooking().getId());
        assertThat(grams(rice)).isEqualTo(400, within(1e-6));
        assertThat(cooked.cooking().getDay()).isEqualTo(today());
        assertThat(planService.open()).isEmpty();
        assertThat(planService.reservations()).isEmpty();
        cookingService.undo(cooked.cooking());
        assertThat(planService.open()).extracting(PlannedRecipe::getUuid).containsExactly(planned.getUuid());
        assertThat(grams(rice)).isEqualTo(600, within(1e-6));
        // cooked on its page: the same plan
        cookingService.cook(dish, CookingService.Request.of(1, false));
        assertThat(planService.open()).as("one for a later day is another cooking").hasSize(1);
        planService.change(planned, new Wish(1.0, null, today(), true));
        cookingService.cook(dish, CookingService.Request.of(1, false));
        assertThat(planService.open()).isEmpty();
    }

    @Test
    void aPlanWhoseDayIsOverHoldsNothingUntilItIsMoved() throws Exception {
        login();
        Food rice = food("rice");
        Food dish = recipe("dish", rice, 400);
        PlannedRecipe planned = plan(dish, 1, today());
        assertThat(row(rice)).isNotNull();
        PlannedRecipe over = planService.planned(planned.getUuid());
        over.setDay(today().minusDays(1));
        planService.save(over);
        assertThat(row(rice)).isNull();
        assertThat(planService.missing()).isEmpty();
        assertThat(planService.open()).singleElement().satisfies(one -> assertThat(one.isPast(today())).isTrue());
        assertThatThrownBy(() -> planService.change(planned, new Wish(1.0, null, today().minusDays(3), true)))
                .isInstanceOf(IllegalArgumentException.class);
        planService.change(planned, new Wish(1.0, null, null, true));
        assertThat(row(rice)).isNotNull();
    }

    // --- the list follows the plans ---

    @Test
    void addsUpOverThePlansInWholePackagesAndFollowsTheirChanges() throws Exception {
        login();
        Food rice = food("rice");
        Food loose = food("carrots", List.of());
        packages(rice, 1);
        Food dish = recipe("dish", rice, 300, loose, 130);
        Food other = recipe("other", rice, 250);
        PlannedRecipe one = plan(dish, 1, today().plusDays(1));
        PlannedRecipe two = plan(other, 1, today().plusDays(2));
        // 550 g less the 200 at home: two packages of 200
        assertThat(row(rice).item()).satisfies(item -> {
            assertThat(item.getUnit()).isEqualTo(StockUnit.PACKAGE);
            assertThat(item.getAmount()).isEqualTo(2);
            assertThat(item.getSize()).isEqualTo(200);
            assertThat(item.getOrigin()).isEqualTo(ShoppingItemOrigin.PLAN);
        });
        assertThat(row(rice).plans()).extracting(PlannedRecipe::getUuid).containsExactly(one.getUuid(), two.getUuid());
        assertThat(row(loose).item()).satisfies(item -> {
            assertThat(item.getUnit()).isEqualTo(StockUnit.GRAMS);
            assertThat(item.getAmount()).isEqualTo(130);
        });
        String uuid = row(rice).item().getUuid();
        planService.change(one, new Wish(2.0, null, today().plusDays(1), true));
        assertThat(row(rice).item().getUuid()).isEqualTo(uuid);
        assertThat(row(rice).item().getAmount()).isEqualTo(4);
        assertThat(row(loose).item().getAmount()).isEqualTo(260);
        planService.cancel(two);
        assertThat(row(rice).item().getAmount()).isEqualTo(2);
        // not on the list by the user's wish
        planService.change(one, new Wish(2.0, null, today().plusDays(1), false));
        assertThat(listService.rows()).isEmpty();
        planService.change(one, new Wish(2.0, null, today().plusDays(1), true));
        assertThat(listService.rows()).hasSize(2);
        // bought in another size since
        Lot big = stockService.add(NewLot.of(rice, StockUnit.PACKAGE, 1.0, 1000.0).at(fridge()));
        assertThat(row(rice)).isNull();
        stockService.ranOut(big.item());
        assertThat(row(rice).item()).satisfies(item -> {
            assertThat(item.getAmount()).isEqualTo(1);
            assertThat(item.getSize()).isEqualTo(1000);
        });
        planService.cancel(one);
        assertThat(listService.rows()).isEmpty();
    }

    @Test
    void whatTheUserTypedOrChangedStaysAsItIs() throws Exception {
        login();
        Food rice = food("rice");
        Food milk = food("milk");
        Food dish = recipe("dish", rice, 400, milk, 200);
        ShoppingItem soap = listService.add(NewItem.of("Dish soap")).item();
        ShoppingItem typed = listService.add(NewItem.of(rice, StockUnit.PACKAGE, 1.0)).item();
        PlannedRecipe one = plan(dish, 1, today().plusDays(1));
        // 400 g needed, 200 typed: the rest is a row of its own
        List<Row> rices = listService.rows().stream().filter(row -> row.item().getFood() != null
                && row.item().getFood().getId().equals(rice.getId())).toList();
        assertThat(rices).extracting(row -> row.item().getAmount()).containsExactly(1.0, 1.0);
        assertThat(rices).filteredOn(row -> row.item().getUuid().equals(typed.getUuid())).singleElement()
                .satisfies(row -> assertThat(row.plans()).hasSize(1));

        Row changed = listService.change(row(milk).item(), null, null, StockUnit.PACKAGE, 3.0, null, null);
        assertThat(changed.item().isOwn()).isTrue();
        planService.change(one, new Wish(5.0, null, today().plusDays(1), true));
        assertThat(row(milk).item().getAmount()).as("the user said three").isEqualTo(3);
        planService.cancel(one);
        assertThat(listService.rows()).extracting(row -> row.item().getUuid())
                .containsExactlyInAnyOrder(soap.getUuid(), typed.getUuid(), changed.item().getUuid());
        assertThat(listService.rows()).allSatisfy(row -> assertThat(row.plans()).isEmpty());

        // typed again: one row
        listService.add(NewItem.of(rice, StockUnit.PACKAGE, 2.0));
        assertThat(row(rice).item().getAmount()).isEqualTo(3);
        listService.add(NewItem.of("dish SOAP"));
        assertThat(listService.rows()).hasSize(3);
    }

    @Test
    void whatWasTakenOffTheListDoesNotComeBackForTheSamePlans() throws Exception {
        login();
        Food rice = food("rice");
        Food dish = recipe("dish", rice, 400);
        PlannedRecipe one = plan(dish, 1, today().plusDays(1));
        listService.remove(row(rice).item());
        assertThat(row(rice)).isNull();
        planService.change(one, new Wish(2.0, null, today().plusDays(2), true));
        assertThat(row(rice)).isNull();
        PlannedRecipe two = plan(dish, 1, today().plusDays(4));
        assertThat(row(rice).item().getAmount()).isEqualTo(2);
        assertThat(row(rice).plans()).extracting(PlannedRecipe::getUuid).containsExactly(two.getUuid());
    }

    @Test
    void whatRanOutIsOnlyOffered() throws Exception {
        login();
        Food rice = food("rice");
        Food salt = food("salt");
        Food pepper = food("pepper");
        stockService.ranOut(packages(rice, 1).item());
        for (Map.Entry<Food, StapleLevel> staple : Map.of(salt, StapleLevel.LOW, pepper, StapleLevel.HAVE).entrySet()) {
            stockService.add(new NewLot(staple.getKey(), null, null, StockUnit.STAPLE, null, null, staple.getValue(), fridge(),
                    null, null, null, null, null, null, null, null, null, null));
        }
        assertThat(listService.rows()).isEmpty();
        assertThat(listService.offers(10)).extracting(offer -> offer.item().getFood().getId(), ShoppingListService.Offer::low)
                .containsExactly(tuple(salt.getId(), true), tuple(rice.getId(), false));
        listService.add(new NewItem(rice, null, null, null, null, null, ShoppingItemOrigin.RAN_OUT, "k"));
        listService.add(new NewItem(rice, null, null, null, null, null, ShoppingItemOrigin.RAN_OUT, "k"));
        assertThat(listService.rows()).singleElement()
                .satisfies(row -> assertThat(row.item().getOrigin()).isEqualTo(ShoppingItemOrigin.RAN_OUT));
        assertThat(listService.offers(10)).extracting(offer -> offer.item().getFood().getId()).containsExactly(salt.getId());
        // a staple known only by its name is not offered beside the food of that name on the list
        stockService.add(new NewLot(null, pepper.getName().toUpperCase(), null, StockUnit.STAPLE, null, null, StapleLevel.LOW, fridge(),
                null, null, null, null, null, null, null, null, null, null));
        assertThat(listService.offers(10)).hasSize(2);
        listService.add(NewItem.of(pepper, null, null));
        assertThat(listService.offers(10)).extracting(offer -> offer.item().getFood().getId()).containsExactly(salt.getId());
    }

    // --- in the shop ---

    @Test
    void scanningTicksTheFoodItsVersionsAndWhatStandsForIt() throws Exception {
        login();
        Food butter = food("butter");
        Food margarine = food("margarine");
        Food rice = food("rice");
        linkService.standFor(butter, margarine);
        Food dish = recipe("dish", rice, 400, butter, 100);
        plan(dish, 1, today().plusDays(1));
        listService.add(NewItem.of("Candles"));
        ShoppingTrip trip = tripService.begin();
        StockScanService.Scanned scanned = scanService.scan(trip, rice.getBarcodes().getFirst(), "s1");
        assertThat(scanned.ticked()).isEqualTo(row(rice).item().getUuid());
        assertThat(scanService.scan(trip, margarine.getBarcodes().getFirst(), "s2").ticked())
                .isEqualTo(row(butter).item().getUuid());
        Food tea = food("tea");
        assertThat(scanService.scan(trip, tea.getBarcodes().getFirst(), "s3").ticked()).isNull();
        assertThat(scanService.addLoose(trip, null, "candles", "s4").ticked()).isEqualTo(row("Candles").item().getUuid());
        assertThat(listService.rows()).hasSize(3).allMatch(Row::isTicked);

        // out of the basket again: to be bought again
        Lot lot = stockService.byKey("s1");
        stockService.addMore(lot.item(), -lot.left(), "s5");
        assertThat(row(rice).isTicked()).isFalse();
        tripService.finish(trip);
        // what was bought waits to be put away, what was not stays
        assertThat(listService.rows()).singleElement().satisfies(row ->
                assertThat(row.item().getFood().getId()).isEqualTo(rice.getId()));
        assertThat(stockService.stock()).hasSize(3).allMatch(one -> one.item().isWaiting());
    }

    @Test
    void anotherBrandIsTickedByHandAndRemembered() throws Exception {
        login();
        Food oil = food("oil");
        Food brand = food("oil of a brand");
        ShoppingItem item = listService.add(NewItem.of(oil, StockUnit.PACKAGE, 1.0)).item();
        ShoppingTrip trip = tripService.begin();
        assertThat(scanService.scan(trip, brand.getBarcodes().getFirst(), "s1").ticked()).isNull();
        Row ticked = listService.tick(new Tick("t1", item.getUuid(), trip.getUuid(), "s1", true, null, null, null, null, null,
                null));
        assertThat(ticked.isTicked()).isTrue();
        assertThat(ticked.lot().item().getFood().getId()).isEqualTo(brand.getId());
        assertThat(stockService.ofTrip(trip)).as("what was scanned is not put in twice").hasSize(1);
        assertThat(linkService.standIns().get(oil.sameUuid())).extracting(Food::getId).containsExactly(brand.getId());
        // the scan stays in the basket when the tick is taken back
        listService.untick(item.getUuid(), "u1", "t1");
        assertThat(stockService.ofTrip(trip)).hasSize(1);
        assertThat(row(oil).isTicked()).isFalse();
    }

    @Test
    void looseGoodsTickedByHandComeIntoTheBasketOnceAndLeaveItAgain() throws Exception {
        login();
        Food apples = food("apples", List.of());
        ShoppingItem item = listService.add(NewItem.of(apples, StockUnit.GRAMS, 800.0)).item();
        ShoppingItem soap = listService.add(new NewItem(null, "Soap", null, null, null, true, null, null)).item();
        Tick tick = new Tick("t1", item.getUuid(), null, null, false, apples, apples.getName(), StockUnit.GRAMS, 800.0, null,
                false);
        listService.tick(tick);
        listService.tick(tick);
        ShoppingTrip trip = tripService.current();
        assertThat(stockService.ofTrip(trip)).singleElement().satisfies(lot -> assertThat(lot.left()).isEqualTo(800));
        listService.untick(item.getUuid(), "u1", "t1");
        listService.untick(item.getUuid(), "u1", "t1");
        // the tick again, late: it was taken back
        listService.tick(tick);
        assertThat(stockService.ofTrip(trip)).isEmpty();
        assertThat(row(apples).isTicked()).isFalse();
        // an untick before its tick
        listService.untick(item.getUuid(), "u2", "t2");
        listService.tick(new Tick("t2", item.getUuid(), trip.getUuid(), null, false, apples, null, StockUnit.GRAMS, 800.0, null,
                false));
        assertThat(row(apples).isTicked()).isFalse();
        // nothing to eat is only ticked
        listService.tick(Tick.of(soap));
        assertThat(stockService.ofTrip(trip)).isEmpty();
        assertThat(row("Soap").isTicked()).isTrue();
        tripService.finish(trip);
        assertThat(listService.rows()).extracting(row -> row.item().getUuid()).containsExactly(item.getUuid());
        assertThat(listService.add(NewItem.of("soap")).item().isNotFood()).as("as the last time").isTrue();
    }

    @Test
    void ticksThatArriveLateStillBuyWhatWasBought() throws Exception {
        login();
        Food rice = food("rice");
        Food dish = recipe("dish", rice, 200);
        PlannedRecipe one = plan(dish, 1, today().plusDays(1));
        Row row = row(rice);
        ShoppingTrip trip = tripService.begin();
        scanService.addLoose(trip, null, "bread", "s0");
        tripService.finish(trip);
        listService.tick(new Tick("t1", row.item().getUuid(), trip.getUuid(), null, false, rice, null, StockUnit.PACKAGE, 1.0,
                200.0, false));
        assertThat(listService.rows()).isEmpty();
        assertThat(stockService.stock()).hasSize(2).allMatch(lot -> lot.item().isWaiting());
        assertThat(tripService.current()).isNull();
        // the plan was changed meanwhile and its row is gone
        planService.cancel(one);
        listService.tick(new Tick("t2", "gone", trip.getUuid(), null, false, rice, null, StockUnit.PACKAGE, 2.0, 200.0, false));
        assertThat(stockService.byKey("t2").left()).isEqualTo(2);
        listService.tick(new Tick("t2", "gone", trip.getUuid(), null, false, rice, null, StockUnit.PACKAGE, 2.0, 200.0, false));
        assertThat(grams(rice)).isEqualTo(600);
    }

    @Test
    void aDroppedTripLeavesTheListAsItWasAndABoughtRowOfAPlanIsNotAskedForAgain() throws Exception {
        login();
        Food rice = food("rice");
        Food dish = recipe("dish", rice, 400);
        plan(dish, 1, today().plusDays(1));
        ShoppingTrip trip = tripService.begin();
        listService.tick(Tick.of(row(rice).item()));
        assertThat(row(rice).isTicked()).isTrue();
        tripService.drop(trip);
        assertThat(row(rice).isTicked()).isFalse();
        assertThat(stockService.stock()).isEmpty();
        // the user said one is enough
        listService.change(row(rice).item(), null, null, StockUnit.PACKAGE, 1.0, 200.0, null);
        listService.tick(Tick.of(row(rice).item()));
        tripService.finish(tripService.current());
        assertThat(row(rice)).isNull();
        assertThat(grams(rice)).isEqualTo(200);
    }

    @Test
    void boughtWithoutScanningIsOffTheList() throws Exception {
        login();
        Food rice = food("rice");
        Food tea = food("tea");
        listService.add(NewItem.of(rice, StockUnit.PACKAGE, 1.0));
        listService.add(NewItem.of(tea, null, null));
        listService.bought(List.of(packages(rice, 1).item()));
        assertThat(listService.rows()).extracting(row -> row.item().getFood().getId()).containsExactly(tea.getId());
    }

    // --- whose it is, and the data file ---

    @Test
    void onlyTheUsersOwnPlansAndRows() throws Exception {
        login();
        Food rice = food("rice");
        Food dish = recipe("dish", rice, 400);
        PlannedRecipe planned = plan(dish, 1, today());
        ShoppingItem item = row(rice).item();

        login();
        assertThat(planService.open()).isEmpty();
        assertThat(listService.rows()).isEmpty();
        assertThatThrownBy(() -> plan(dish, 1, today())).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> planService.planned(planned.getUuid())).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> planService.cancel(planned)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> planService.cooked(planned, null, null)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> listService.row(item.getUuid())).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> listService.remove(item)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> listService.add(NewItem.of(rice, null, null))).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> listService.add(NewItem.of(" "))).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void theDataFileHasThePlansAndTheList() throws Exception {
        login();
        Food rice = food("rice");
        Food milk = food("milk");
        Food dish = recipe("dish", rice, 400, milk, 200);
        plan(dish, 2, today().plusDays(1));
        listService.add(new NewItem(null, "Soap", null, null, null, true, null, null));
        listService.add(NewItem.of(food("tea"), StockUnit.PACKAGE, 2.0));
        listService.change(row(milk).item(), null, null, StockUnit.PACKAGE, 5.0, 200.0, null);
        int rows = listService.rows().size();
        assertThat(rows).isEqualTo(4);
        String json = transferService.exportData();
        transferService.importData(json);
        assertThat(planService.open()).hasSize(1);
        assertThat(listService.rows()).hasSize(rows);

        login();
        assertThat(transferService.importData(json).warnings()).isEmpty();
        assertThat(planService.open()).singleElement().satisfies(one -> {
            assertThat(one.getRecipe().getName()).isEqualTo(dish.getName());
            assertThat(one.getAmount()).isEqualTo(2);
            assertThat(one.getDay()).isEqualTo(today().plusDays(1));
        });
        List<Row> loaded = listService.rows();
        assertThat(loaded).hasSize(rows);
        assertThat(loaded).filteredOn(row -> row.item().isNotFood()).singleElement();
        assertThat(loaded).filteredOn(row -> row.item().isOwn()).singleElement().satisfies(row -> {
            assertThat(row.item().getAmount()).isEqualTo(5);
            assertThat(row.plans()).hasSize(1);
        });
    }

    @Test
    void aReplacedFoodIsReplacedInPlansAndList() throws Exception {
        login();
        Food rice = food("rice");
        Food better = food("better rice");
        listService.add(NewItem.of(rice, StockUnit.PACKAGE, 2.0));
        stockService.replaceFood(rice, better);
        assertThat(listService.rows()).singleElement()
                .satisfies(row -> assertThat(row.item().getFood().getId()).isEqualTo(better.getId()));
    }
}
