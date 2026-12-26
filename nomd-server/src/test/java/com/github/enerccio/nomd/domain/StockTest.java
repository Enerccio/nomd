package com.github.enerccio.nomd.domain;

import com.github.enerccio.llm.commons.domain.service.SettingService;
import com.github.enerccio.llm.commons.domain.security.model.User;
import com.github.enerccio.nomd.domain.collections.FoodKind;
import com.github.enerccio.nomd.domain.collections.Nutrient;
import com.github.enerccio.nomd.domain.collections.StapleLevel;
import com.github.enerccio.nomd.domain.collections.StockDateKind;
import com.github.enerccio.nomd.domain.collections.StockMoveKind;
import com.github.enerccio.nomd.domain.collections.StockUnit;
import com.github.enerccio.nomd.domain.collections.StoragePlace;
import com.github.enerccio.nomd.domain.model.Portion;
import com.github.enerccio.nomd.domain.model.impl.DiaryEntry;
import com.github.enerccio.nomd.domain.model.impl.Food;
import com.github.enerccio.nomd.domain.model.impl.StockItem;
import com.github.enerccio.nomd.domain.model.impl.StockPlace;
import com.github.enerccio.nomd.domain.model.impl.settings.UserSetting;
import com.github.enerccio.nomd.domain.repository.DiaryEntryRepository;
import com.github.enerccio.nomd.domain.service.DataTransferService;
import com.github.enerccio.nomd.domain.service.DiaryEntryService;
import com.github.enerccio.nomd.domain.service.FoodEditService;
import com.github.enerccio.nomd.domain.service.FoodService;
import com.github.enerccio.nomd.domain.service.StockPlaceService;
import com.github.enerccio.nomd.domain.service.StockService;
import com.github.enerccio.nomd.domain.service.StockService.Lot;
import com.github.enerccio.nomd.domain.service.StockService.NewLot;
import com.github.enerccio.nomd.test.NomdTestBase;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.within;

/** The inventory: its ledger, what the diary takes from it and gives back, dates, places, staples, and whose it is. */
class StockTest extends NomdTestBase {

    @Autowired
    private StockService stockService;
    @Autowired
    private StockPlaceService placeService;
    @Autowired
    private FoodService foodService;
    @Autowired
    private FoodEditService foodEditService;
    @Autowired
    private DiaryEntryService diaryService;
    @Autowired
    private DiaryEntryRepository entryRepository;
    @Autowired
    private DataTransferService transferService;
    @Autowired
    private SettingService settingService;

    private LocalDate today() throws Exception {
        return settingService.getOrCreate(UserSetting.class).dayOf(LocalDateTime.now());
    }

    /** A food with a package of 200 g. */
    private Food udon() throws Exception {
        Food food = new Food();
        food.setName(uniqueName("udon"));
        food.setPortions(List.of(new Portion("package", "1 package (200 g)", 200.0)));
        food = foodService.save(food);
        foodService.setNutrients(food, Map.of(Nutrient.ENERGY, 130.0), null);
        return food;
    }

    @Autowired
    private org.springframework.transaction.PlatformTransactionManager transactions;

    private interface Work {
        void run() throws Exception;
    }

    private void inTransaction(Work work) {
        new org.springframework.transaction.support.TransactionTemplate(transactions).executeWithoutResult(status -> {
            try {
                work.run();
            } catch (Exception e) {
                throw new IllegalStateException(e);
            }
        });
    }

    private StockPlace place(StoragePlace kind) throws Exception {
        return placeService.places().stream().filter(p -> p.getKind() == kind).findFirst().orElseThrow();
    }

    private Lot packages(Food food, double count, LocalDate until) throws Exception {
        return stockService.add(NewLot.of(food, StockUnit.PACKAGE, count, null).at(place(StoragePlace.ROOM))
                .until(until, StockDateKind.BEST_BEFORE));
    }

    private double left(Lot lot) throws Exception {
        return stockService.lot(lot.item().getUuid()).left();
    }

    private double total(Food food) throws Exception {
        return stockService.ofFood(food).stream().mapToDouble(Lot::left).sum();
    }

    @Test
    void everyUserHasThePlaceToPutAwayAndShelvesToStartWith() throws Exception {
        login();
        List<StockPlace> places = placeService.places();
        assertThat(places).hasSize(4);
        assertThat(places.getFirst().isWaiting()).isTrue();
        assertThat(places.subList(1, 4)).extracting(StockPlace::getKind)
                .containsExactly(StoragePlace.FRIDGE, StoragePlace.FREEZER, StoragePlace.ROOM);
        assertThat(placeService.places()).extracting(StockPlace::getId)
                .containsExactlyElementsOf(places.stream().map(StockPlace::getId).toList());
        assertThatThrownBy(() -> placeService.remove(places.getFirst())).isInstanceOf(IllegalArgumentException.class);

        StockPlace cellar = placeService.add("Cellar", StoragePlace.ROOM);
        assertThat(placeService.arrange(List.of(cellar)).get(1).getId()).isEqualTo(cellar.getId());
        Lot lot = stockService.add(NewLot.of(udon(), null, 1.0, null).at(cellar));
        placeService.remove(cellar);
        assertThat(stockService.lot(lot.item().getUuid()).item().isWaiting()).isTrue();
    }

    @Test
    void loggingTakesFromTheOpenedLotThenFromWhatEndsSoonest() throws Exception {
        login();
        Food udon = udon();
        Lot later = packages(udon, 2, today().plusDays(60));
        Lot sooner = packages(udon, 1, today().plusDays(10));
        assertThat(sooner.item().getSize()).isEqualTo(200.0);
        Lot opened = stockService.open(later.item(), null);
        assertThat(opened.item().getOpenedOn()).isEqualTo(today());
        assertThat(opened.left()).isEqualTo(1);
        assertThat(left(later)).isEqualTo(1);

        // 100 g: half the opened packet
        diaryService.log(today(), udon, 100, null, null);
        assertThat(left(opened)).isCloseTo(0.5, within(1e-9));
        // 200 g more: the rest of it, then half of the one that ends sooner, which is opened for it
        DiaryEntry second = diaryService.log(today(), udon, 1, "package", null);
        assertThat(left(opened)).isZero();
        assertThat(left(sooner)).isZero();
        assertThat(left(later)).isEqualTo(1);
        List<Lot> lots = stockService.ofFood(udon);
        assertThat(lots).hasSize(2);
        assertThat(lots.getFirst().left()).isCloseTo(0.5, within(1e-9));
        assertThat(lots.getFirst().item().getUntilDay()).isEqualTo(today().plusDays(10));
        assertThat(stockService.takenBy(List.of(second)).get(second.getId())).extracting(StockService.Taken::grams)
                .containsExactly(100.0, 100.0);
    }

    @Test
    void anEntryChangedDeletedAndRestoredCorrectsTheStock() throws Exception {
        login();
        Food udon = udon();
        Lot lot = packages(udon, 3, null);
        DiaryEntry entry = diaryService.log(today(), udon, 100, null, null);
        assertThat(total(udon)).isCloseTo(2.5, within(1e-9));
        assertThat(stockService.ofFood(udon)).hasSize(2);

        entry = diaryService.change(entry, 400, null, null);
        assertThat(total(udon)).isCloseTo(1, within(1e-9));
        // two whole packets were taken: none is open
        assertThat(stockService.ofFood(udon)).singleElement().satisfies(l -> assertThat(l.item().getOpenedOn()).isNull());

        entry = diaryService.change(entry, 50, null, null);
        assertThat(total(udon)).isCloseTo(2.75, within(1e-9));
        diaryService.remove(List.of(entry));
        assertThat(total(udon)).isCloseTo(3, within(1e-9));
        assertThat(stockService.ofFood(udon)).singleElement();
        // out of the trash again
        long restored = entry.getId();
        inTransaction(() -> {
            DiaryEntry deleted = entryRepository.find(restored);
            deleted.setDeleted(false);
            entryRepository.save(deleted);
        });
        assertThat(total(udon)).isCloseTo(2.75, within(1e-9));

        // an entry changed when it had taken nothing takes nothing
        Food other = udon();
        DiaryEntry before = diaryService.log(today(), other, 100, null, null);
        packages(other, 1, null);
        diaryService.change(before, 150, null, null);
        assertThat(total(other)).isEqualTo(1);
        assertThat(lot.item().getUnit()).isEqualTo(StockUnit.PACKAGE);
    }

    @Test
    void moreThanThereIsEmptiesItAndIsLoggedWhole() throws Exception {
        login();
        Food udon = udon();
        Lot lot = packages(udon, 1, null);
        DiaryEntry entry = diaryService.log(today(), udon, 500, null, null);
        assertThat(entry.getGrams()).isEqualTo(500.0);
        assertThat(left(lot)).isZero();
        assertThat(stockService.stock()).isEmpty();
        // saved again as it is: nothing more is taken from what is bought later
        packages(udon, 2, null);
        diaryService.change(diaryService.findDay(today()).getFirst(), 500, null, "12:00");
        assertThat(total(udon)).isEqualTo(2);
    }

    @Test
    void plannedEntriesTakeNothingUntilTheyAreEaten() throws Exception {
        login();
        Food udon = udon();
        packages(udon, 2, null);
        DiaryEntry plan = diaryService.add(today(), udon, 200, null, null, null,
                com.github.enerccio.nomd.domain.collections.MatchMethod.MANUAL, true);
        assertThat(total(udon)).isEqualTo(2);
        DiaryEntry eaten = diaryService.eaten(plan);
        assertThat(total(udon)).isEqualTo(1);
        diaryService.change(eaten, 200, null, null, true);
        assertThat(total(udon)).isEqualTo(2);
        diaryService.convertPlanned(today());
        assertThat(total(udon)).isEqualTo(1);
        // copied: eaten once more
        diaryService.copy(diaryService.findDay(today()), today(), null);
        assertThat(total(udon)).isZero();
    }

    @Test
    void theSwitchPutsItBackAndTakesItAgain() throws Exception {
        login();
        Food udon = udon();
        packages(udon, 1, null);
        DiaryEntry entry = diaryService.log(today(), udon, 50, null, null);
        assertThat(total(udon)).isCloseTo(0.75, within(1e-9));
        stockService.setFromStock(entry, false);
        assertThat(total(udon)).isEqualTo(1);
        assertThat(stockService.takenBy(List.of(entry))).isEmpty();
        stockService.setFromStock(entry, true);
        assertThat(total(udon)).isCloseTo(0.75, within(1e-9));
        diaryService.add(today(), udon, 50, null, null, null,
                com.github.enerccio.nomd.domain.collections.MatchMethod.MANUAL, false, false);
        assertThat(total(udon)).isCloseTo(0.75, within(1e-9));
    }

    @Test
    void anotherFoodInAnEntryPutsTheFirstBackAndADayBeforeItWasBoughtTakesNothing() throws Exception {
        login();
        Food udon = udon();
        Food soba = udon();
        packages(udon, 1, null);
        packages(soba, 1, null);
        DiaryEntry entry = diaryService.log(today(), udon, 200, null, null);
        assertThat(total(udon)).isZero();
        diaryService.replaceFood(List.of(entry), soba);
        assertThat(total(udon)).isEqualTo(1);
        assertThat(total(soba)).isZero();
        diaryService.log(today().minusDays(1), udon, 200, null, null);
        assertThat(total(udon)).isEqualTo(1);
    }

    @Test
    void whatHappenedToAnOpenedPacketSinceStaysWhenItsEntryIsTakenBack() throws Exception {
        login();
        Food udon = udon();
        packages(udon, 2, null);
        DiaryEntry entry = diaryService.log(today(), udon, 100, null, null);
        Lot opened = stockService.ofFood(udon).getFirst();
        stockService.move(opened.item(), place(StoragePlace.FRIDGE), null, false);
        diaryService.remove(List.of(entry));
        assertThat(total(udon)).isCloseTo(2, within(1e-9));
        assertThat(left(opened)).isCloseTo(1, within(1e-9));
        assertThat(stockService.lot(opened.item().getUuid()).item().getPlace().getKind()).isEqualTo(StoragePlace.FRIDGE);
    }

    @Test
    void piecesGramsAndSupplementsAreTakenInTheirUnit() throws Exception {
        login();
        Food apple = udon();
        Lot pieces = stockService.add(NewLot.of(apple, StockUnit.PIECE, 6.0, 150.0));
        diaryService.log(today(), apple, 300, null, null);
        assertThat(left(pieces)).isCloseTo(4, within(1e-9));
        Food carrots = udon();
        Lot loose = stockService.add(NewLot.of(carrots, StockUnit.GRAMS, 800.0, null));
        diaryService.log(today(), carrots, 250, null, null);
        assertThat(left(loose)).isCloseTo(550, within(1e-9));
        Food pills = new Food();
        pills.setName(uniqueName("vitamin"));
        pills.setKind(FoodKind.SUPPLEMENT);
        pills.setUnitName("tablet");
        pills.setPortions(List.of(Portion.ofUnits("package", "1 package", 90.0, null)));
        pills = foodService.save(pills);
        Lot box = stockService.add(NewLot.of(pills, null, 1.0, null));
        assertThat(box.item().getSize()).isEqualTo(90.0);
        diaryService.log(today(), pills, 3, null, null);
        assertThat(stockService.ofFood(pills).getFirst().measure()).isCloseTo(87, within(1e-9));
        // a package nobody weighed can't be taken off by weight, and nothing stands in the way
        Food bread = new Food();
        bread.setName(uniqueName("bread"));
        bread = foodService.save(bread);
        Lot loaf = stockService.add(NewLot.of(bread, null, 1.0, null));
        diaryService.log(today(), bread, 80, null, null);
        assertThat(left(loaf)).isEqualTo(1);
    }

    @Test
    void correctingThrowingAwayAndTakingAreMovesThatCanBeRead() throws Exception {
        login();
        Food udon = udon();
        Lot lot = packages(udon, 4, null);
        stockService.correct(lot.item(), 3);
        stockService.take(lot.item(), 1);
        stockService.throwAway(lot.item(), 0.5);
        assertThat(left(lot)).isCloseTo(1.5, within(1e-9));
        Lot closed = stockService.throwAway(lot.item(), null);
        assertThat(closed.left()).isZero();
        assertThat(stockService.stock()).isEmpty();
        assertThat(stockService.moves(lot.item())).extracting(m -> m.getKind()).containsExactly(StockMoveKind.THROWN_AWAY,
                StockMoveKind.THROWN_AWAY, StockMoveKind.EATEN, StockMoveKind.CORRECTED, StockMoveKind.BOUGHT);
        assertThat(stockService.thrownAway(today(), today())).hasSize(2)
                .anySatisfy(t -> assertThat(t.grams()).isCloseTo(300, within(1e-6)));
        assertThatThrownBy(() -> stockService.open(lot.item(), null)).isInstanceOf(IllegalArgumentException.class);
        assertThat(stockService.undoThrowAway(lot.item()).left()).isCloseTo(1.5, within(1e-9));
    }

    @Test
    void ranOutEmptiesEveryLotAsACorrectionAndCanBeTakenBack() throws Exception {
        login();
        Food udon = udon();
        Lot shelf = packages(udon, 2, today().plusDays(5));
        Lot freezer = stockService.add(StockService.NewLot.of(udon, null, 3.0, 200.0).at(place(StoragePlace.FREEZER)));
        assertThat(stockService.usedUp(10)).isEmpty();

        assertThat(stockService.ranOut(shelf.item()).left()).isZero();
        assertThat(stockService.ofFood(udon)).isEmpty();
        assertThat(stockService.stock()).isEmpty();
        assertThat(stockService.thrownAway(today(), today())).isEmpty();
        // still there to be bought again, once
        assertThat(stockService.usedUp(10)).singleElement()
                .satisfies(lot -> assertThat(lot.item().getFood().getId()).isEqualTo(udon.getId()));

        assertThat(stockService.undoRanOut(shelf.item()).left()).isEqualTo(2);
        assertThat(left(freezer)).isEqualTo(3);
        assertThat(stockService.usedUp(10)).isEmpty();
    }

    @Test
    void aStapleThatRanOutIsOutAndGetsItsLevelBack() throws Exception {
        login();
        Food udon = udon();
        Lot staple = stockService.add(StockService.NewLot.of(udon, StockUnit.STAPLE, null, null)
                .at(place(StoragePlace.ROOM)));
        stockService.setLevel(staple.item(), StapleLevel.LOW);
        assertThat(stockService.ranOut(staple.item()).item().getLevel()).isEqualTo(StapleLevel.OUT);
        assertThat(stockService.usedUp(10)).hasSize(1);
        assertThat(stockService.undoRanOut(staple.item()).item().getLevel()).isEqualTo(StapleLevel.LOW);
        assertThat(stockService.usedUp(10)).isEmpty();
    }

    @Test
    void theLastOneIsTold() throws Exception {
        login();
        Food udon = udon();
        packages(udon, 2, null);
        assertThat(stockService.tookLast(List.of(diaryService.add(today(), udon, 200, null, null, null)))).isEmpty();
        assertThat(stockService.tookLast(List.of(diaryService.add(today(), udon, 500, null, null, null)))).hasSize(1);
        // nothing at home, nothing told
        assertThat(stockService.tookLast(List.of(diaryService.add(today(), udon, 200, null, null, null)))).isEmpty();
    }

    @Test
    void datesFollowOpeningFreezingAndThePlace() throws Exception {
        login();
        Food udon = udon();
        Lot lot = packages(udon, 2, today().plusDays(20));
        stockService.setDate(lot.item(), today().plusDays(20), StockDateKind.USE_BY, 3);
        Lot opened = stockService.open(lot.item(), null);
        assertThat(opened.item().getUntil()).isEqualTo(today().plusDays(3));
        assertThat(stockService.expiring()).extracting(l -> l.item().getId()).containsExactly(opened.item().getId());

        // one of them frozen: its date no longer counts, an estimate made there is remembered
        Lot frozen = stockService.move(lot.item(), place(StoragePlace.FREEZER), null, true);
        assertThat(frozen.item().getUntil()).isNull();
        assertThat(frozen.item().getFrozenOn()).isEqualTo(today());
        Lot estimated = stockService.estimate(frozen.item(), 90, "Noodles freeze well");
        assertThat(estimated.item().getUntilKind()).isEqualTo(StockDateKind.ESTIMATED);
        Lot thawed = stockService.move(estimated.item(), place(StoragePlace.FRIDGE), null, false);
        assertThat(thawed.item().getUntil()).isNull();
        Lot next = stockService.move(packages(udon, 1, null).item(), place(StoragePlace.FREEZER), null, true);
        assertThat(next.item().getUntil()).isEqualTo(today().plusDays(90));
        assertThat(next.item().getEstimateNote()).isEqualTo("Noodles freeze well");

        // only a past use by is spoiled
        StockItem item = stockService.setDate(opened.item(), today().minusDays(1), StockDateKind.BEST_BEFORE, null).item();
        assertThat(item.isPast(today())).isTrue();
        assertThat(item.isSpoiled(today())).isFalse();
        item = stockService.setDate(item, today().minusDays(1), StockDateKind.USE_BY, null).item();
        assertThat(item.isSpoiled(today())).isTrue();
    }

    @Test
    void puttingAwaySplitsByDateRemembersThePlaceAndRefillsAStaple() throws Exception {
        login();
        Food udon = udon();
        Lot bought = stockService.add(NewLot.of(udon, null, 3.0, null));
        assertThat(bought.item().isWaiting()).isTrue();
        // eaten before it is put away: it is in the stock at once
        diaryService.log(today(), udon, 200, null, null);
        assertThat(left(bought)).isEqualTo(2);
        Lot first = stockService.putAway(bought.item(), place(StoragePlace.FRIDGE), 1.0, today().plusDays(5),
                StockDateKind.USE_BY, false);
        assertThat(first.item().getId()).isNotEqualTo(bought.item().getId());
        Lot second = stockService.putAway(bought.item(), place(StoragePlace.FRIDGE), null, today().plusDays(9),
                StockDateKind.USE_BY, false);
        assertThat(second.item().getId()).isEqualTo(bought.item().getId());
        assertThat(stockService.ofFood(udon)).extracting(l -> l.item().getUntil())
                .containsExactly(today().plusDays(5), today().plusDays(9));
        assertThat(stockService.remembered(udon).place().getKind()).isEqualTo(StoragePlace.FRIDGE);
        assertThat(stockService.coldPlace(stockService.add(NewLot.of(udon, null, null, null)).item()))
                .isEqualTo(StoragePlace.FRIDGE);

        Food salt = udon();
        Lot staple = stockService.add(new NewLot(salt, null, null, StockUnit.STAPLE, null, null, StapleLevel.LOW,
                place(StoragePlace.ROOM), null, null, null, null, null, null, null, null, null, null));
        diaryService.log(today(), salt, 5, null, null);
        assertThat(staple.item().getLevel()).isEqualTo(StapleLevel.LOW);
        Lot more = stockService.add(NewLot.of(salt, StockUnit.PACKAGE, 1.0, null));
        Lot refilled = stockService.putAway(more.item(), place(StoragePlace.ROOM), null, null, null, false);
        assertThat(refilled.item().getId()).isEqualTo(staple.item().getId());
        assertThat(refilled.item().getLevel()).isEqualTo(StapleLevel.HAVE);
        assertThat(stockService.stock()).filteredOn(l -> l.item().getFood().getId().equals(salt.getId())).hasSize(1);
    }

    @Test
    void anotherSizeOrUnitKeepsWhatIsLeft() throws Exception {
        login();
        Food udon = udon();
        Lot lot = packages(udon, 1, null);
        diaryService.log(today(), udon, 50, null, null);
        Lot opened = stockService.ofFood(udon).getFirst();
        // the package weighed 100 g: half of it is gone
        assertThat(stockService.change(opened.item(), null, null, null, null, 100.0, null).left())
                .isCloseTo(0.5, within(1e-9));
        Lot grams = stockService.change(opened.item(), null, null, StockUnit.GRAMS, 60.0, null, null);
        assertThat(grams.left()).isCloseTo(60, within(1e-9));
        assertThat(grams.item().getSize()).isNull();
        assertThat(lot.item().getId()).isNotNull();
    }

    @Test
    void theSameKeyAddsOnce() throws Exception {
        login();
        Food udon = udon();
        NewLot lot = new NewLot(udon, null, null, null, 2.0, null, null, null, null, null, null, null, null, null, null,
                null, null, "key-1");
        Lot added = stockService.add(lot);
        assertThat(stockService.add(lot).item().getId()).isEqualTo(added.item().getId());
        assertThat(stockService.addMore(added.item(), 1, "key-2").left()).isEqualTo(3);
        assertThat(stockService.addMore(added.item(), 1, "key-2").left()).isEqualTo(3);
        assertThat(stockService.addMore(added.item(), -9, null).left()).isZero();
    }

    @Test
    void nobodySeesOrTakesAnothersFood() throws Exception {
        loginAdmin();
        Food shared = new Food();
        shared.setName(uniqueName("shared"));
        shared.setSource("test-db");
        shared.setSourceId(uniqueName("id"));
        shared = foodService.saveShared(shared);
        User anna = login();
        Lot annas = stockService.add(NewLot.of(shared, StockUnit.PACKAGE, 2.0, 100.0));
        StockPlace shelf = place(StoragePlace.ROOM);
        login();
        assertThat(stockService.stock()).isEmpty();
        assertThatThrownBy(() -> stockService.lot(annas.item().getUuid())).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> stockService.throwAway(annas.item(), null)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> stockService.add(NewLot.of(udon(), null, null, null).at(shelf)))
                .isInstanceOf(IllegalArgumentException.class);
        diaryService.log(today(), shared, 100, null, null);
        loginAs(anna);
        assertThat(left(annas)).isEqualTo(2);
    }

    @Test
    void aMergedFoodKeepsItsStock() throws Exception {
        login();
        Food udon = udon();
        Food same = udon();
        packages(udon, 2, null);
        diaryService.log(today(), udon, 200, null, null);
        foodEditService.merge(udon, same);
        assertThat(total(same)).isEqualTo(1);
    }

    @Test
    void theDataFileHasTheInventoryAndWhatEntriesTook() throws Exception {
        login();
        Food udon = udon();
        Lot lot = packages(udon, 3, today().plusDays(30));
        DiaryEntry entry = diaryService.log(today(), udon, 100, null, null);
        diaryService.add(today(), udon, 10, null, null, null,
                com.github.enerccio.nomd.domain.collections.MatchMethod.MANUAL, false, false);
        stockService.correct(lot.item(), 1);
        double expected = total(udon);
        String json = transferService.exportData();
        JsonObject inventory = JsonParser.parseString(json).getAsJsonObject().getAsJsonObject("inventory");
        assertThat(inventory.getAsJsonArray("places")).hasSize(4);
        assertThat(inventory.getAsJsonArray("items")).hasSize(2);

        // again into the same account: nothing changes
        transferService.importData(json);
        assertThat(total(udon)).isCloseTo(expected, within(1e-9));
        assertThat(stockService.stock()).hasSize(2);

        login();
        assertThat(transferService.importData(json).warnings()).isEmpty();
        List<Lot> lots = stockService.stock();
        assertThat(lots).hasSize(2);
        assertThat(lots.stream().mapToDouble(Lot::left).sum()).isCloseTo(expected, within(1e-9));
        assertThat(lots).allSatisfy(l -> assertThat(l.item().getPlace().getKind()).isEqualTo(StoragePlace.ROOM));
        // the entry imported gives back what it took
        DiaryEntry imported = diaryService.findDay(today()).stream().filter(e -> e.getGrams() == 100).findFirst().orElseThrow();
        diaryService.remove(List.of(imported));
        assertThat(stockService.stock().stream().mapToDouble(Lot::left).sum()).isCloseTo(expected + 0.5, within(1e-9));
        assertThat(diaryService.findDay(today())).singleElement().satisfies(e -> assertThat(e.isNotFromStock()).isTrue());
        assertThat(entry.getGrams()).isEqualTo(100.0);
    }
}
