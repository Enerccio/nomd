package com.github.enerccio.nomd.domain;

import com.github.enerccio.llm.commons.domain.security.model.User;
import com.github.enerccio.nomd.domain.collections.FoodKind;
import com.github.enerccio.nomd.domain.collections.Nutrient;
import com.github.enerccio.nomd.domain.collections.ShareStatus;
import com.github.enerccio.nomd.domain.model.Portion;
import com.github.enerccio.nomd.domain.model.impl.DiaryEntry;
import com.github.enerccio.nomd.domain.model.impl.Food;
import com.github.enerccio.nomd.domain.model.impl.FoodShare;
import com.github.enerccio.nomd.domain.model.impl.RecipeIngredient;
import com.github.enerccio.nomd.domain.service.DiaryEntryService;
import com.github.enerccio.nomd.domain.service.FoodEditService;
import com.github.enerccio.nomd.domain.service.FoodService;
import com.github.enerccio.nomd.domain.service.FoodShareService;
import com.github.enerccio.nomd.test.NomdTestBase;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.within;

/** Foods, recipes and meals offered to another user, accepted, declined and updated. */
class FoodShareTest extends NomdTestBase {

    private static final LocalDate DAY = LocalDate.of(2026, 5, 4);

    @Autowired
    private FoodShareService shareService;

    @Autowired
    private FoodService foodService;

    @Autowired
    private FoodEditService foodEditService;

    @Autowired
    private DiaryEntryService diaryService;

    private User cook;
    private User guest;

    @BeforeEach
    void users() throws Exception {
        cook = createUser();
        guest = createUser();
        loginAs(cook);
    }

    private Food food(String name, double energy) throws Exception {
        Food food = new Food();
        food.setName(name);
        food.setPortions(List.of(new Portion("piece", "1 piece", 50.0)));
        food = foodService.save(food);
        foodService.setNutrients(food, Map.of(Nutrient.ENERGY, energy, Nutrient.PROTEIN, 10.0), null);
        return foodService.find(food.getId());
    }

    private static RecipeIngredient ingredient(Food food, double amount, String portion) {
        RecipeIngredient ingredient = new RecipeIngredient();
        ingredient.setFood(food);
        ingredient.setAmount(amount);
        ingredient.setPortion(portion);
        return ingredient;
    }

    private Food recipe(String name, RecipeIngredient... ingredients) throws Exception {
        Food recipe = new Food();
        recipe.setName(name);
        recipe.setKind(FoodKind.RECIPE);
        return foodEditService.saveRecipe(recipe, List.of(ingredients)).food();
    }

    private FoodShareService.Accepted acceptFirst(boolean update) throws Exception {
        return shareService.accept(shareService.received().getFirst(), update);
    }

    private double energy(Food food) throws Exception {
        return foodService.getNutrients(food).get(Nutrient.ENERGY);
    }

    @Test
    void anAcceptedRecipeIsAnOwnCopyWithItsFoods() throws Exception {
        Food egg = food(uniqueName("egg"), 150);
        Food sauce = recipe(uniqueName("sauce"), ingredient(egg, 100, null));
        Food pie = recipe(uniqueName("pie"), ingredient(egg, 2, "piece"), ingredient(sauce, 100, null));
        pie.setNotes("Bake it");
        pie = foodService.save(pie);
        shareService.offer(pie, guest.getLogin().toUpperCase(), " Try this ");

        assertThat(shareService.received()).isEmpty();
        loginAs(guest);
        assertThat(shareService.countReceived()).isEqualTo(1);
        FoodShare share = shareService.received().getFirst();
        assertThat(share.getMessage()).isEqualTo("Try this");
        FoodShareService.Look look = shareService.look(share);
        assertThat(look.target()).isNull();
        assertThat(look.created()).isEqualTo(2);
        assertThat(look.parts()).extracting(FoodShareService.Part::mine).containsOnlyNulls();
        assertThat(foodService.findAllForUser()).isEmpty();

        Food mine = shareService.accept(share, false).food();
        assertThat(mine.getOwner().getId()).isEqualTo(guest.getId());
        assertThat(mine.getUuid()).isNotEqualTo(pie.getUuid());
        assertThat(mine.getSharedFrom()).isEqualTo(pie.getUuid());
        assertThat(mine.getNotes()).isEqualTo("Bake it");
        assertThat(energy(mine)).isCloseTo(150, within(1e-6));
        // the egg is copied once, though it is in the sauce too
        assertThat(foodService.findAllForUser()).hasSize(3);
        List<RecipeIngredient> ingredients = foodService.getIngredients(mine);
        assertThat(ingredients).hasSize(2);
        assertThat(ingredients.getFirst().getPortion()).isEqualTo("piece");
        assertThat(ingredients.getFirst().getGrams()).isEqualTo(100.0);
        assertThat(foodService.find(ingredients.getFirst().getFood().getId()).getOwner().getId()).isEqualTo(guest.getId());
        assertThat(shareService.received()).isEmpty();
        assertThatThrownBy(() -> shareService.accept(share, false)).isInstanceOf(IllegalArgumentException.class);

        loginAs(cook);
        FoodShare sent = shareService.sent().getFirst();
        assertThat(sent.getStatus()).isEqualTo(ShareStatus.ACCEPTED);
        assertThat(sent.getContent()).isNull();
    }

    @Test
    void foodsTheRecipientHasAreUsed() throws Exception {
        String milkName = uniqueName("Milk");
        Food byBarcode = food(uniqueName("oat drink"), 40);
        byBarcode.setBarcodes(List.of("4006381333931"));
        byBarcode = foodService.save(byBarcode);
        Food byName = food(milkName, 60);
        Food other = food(uniqueName("flour"), 340);
        Food pancakes = recipe(uniqueName("pancakes"), ingredient(byBarcode, 100, null), ingredient(byName, 2, "piece"),
                ingredient(other, 100, null));
        shareService.offer(pancakes, guest.getLogin(), null);

        loginAs(guest);
        Food myOat = food(uniqueName("my oat drink"), 45);
        myOat.setBarcodes(List.of("4006381333931"));
        myOat = foodService.save(myOat);
        Food myMilk = food(" " + milkName.toLowerCase(), 60.5);
        // the same portion key weighs something else here: the amount goes in grams
        myMilk.setPortions(List.of(new Portion("piece", "1 cup", 200.0)));
        myMilk = foodService.save(myMilk);
        // a food of the same name with other values is another food
        Food myFlour = food(other.getName(), 100);

        FoodShareService.Look look = shareService.look(shareService.received().getFirst());
        assertThat(look.created()).isEqualTo(1);
        List<RecipeIngredient> ingredients = foodService.getIngredients(acceptFirst(false).food());
        assertThat(ingredients.get(0).getFood().getId()).isEqualTo(myOat.getId());
        assertThat(ingredients.get(1).getFood().getId()).isEqualTo(myMilk.getId());
        assertThat(ingredients.get(1).getPortion()).isNull();
        assertThat(ingredients.get(1).getGrams()).isEqualTo(100.0);
        assertThat(ingredients.get(2).getFood().getId()).isNotEqualTo(myFlour.getId());
    }

    @Test
    void anUpdateChangesTheCopyOnlyWhenAccepted() throws Exception {
        Food egg = food(uniqueName("egg"), 150);
        Food butter = food(uniqueName("butter"), 750);
        Food omelette = recipe(uniqueName("omelette"), ingredient(egg, 100, null));
        shareService.offer(omelette, guest.getLogin(), null);
        loginAs(guest);
        Food copy = acceptFirst(false).food();
        copy.setCategory("Mine");
        copy = foodService.save(copy);
        diaryService.log(DAY, copy, 100, null, null);

        loginAs(cook);
        assertThat(shareService.isChanged(shareService.sent().getFirst())).isFalse();
        Thread.sleep(5);
        omelette = foodEditService.saveRecipe(foodService.find(omelette.getId()),
                List.of(ingredient(egg, 50, null), ingredient(butter, 50, null))).food();
        assertThat(shareService.isChanged(shareService.sent().getFirst())).isTrue();
        FoodShare update = shareService.offer(omelette, guest.getLogin(), null);
        assertThat(update.isUpdate()).isTrue();
        assertThat(shareService.sent()).hasSize(1);

        loginAs(guest);
        assertThat(energy(foodService.find(copy.getId()))).isCloseTo(150, within(1e-6));
        FoodShareService.Look look = shareService.look(shareService.received().getFirst());
        assertThat(look.target().getId()).isEqualTo(copy.getId());
        assertThat(look.created()).isEqualTo(1);
        Food updated = acceptFirst(true).food();
        assertThat(updated.getId()).isEqualTo(copy.getId());
        assertThat(updated.getCategory()).isEqualTo("Mine");
        assertThat(energy(updated)).isCloseTo(450, within(1e-6));
        assertThat(diaryService.totals(DAY, DAY).get(Nutrient.ENERGY)).isCloseTo(450, within(1e-6));
        // the egg copied the first time is used again
        assertThat(foodService.findAllForUser()).hasSize(3);
    }

    @Test
    void anUpdatedFoodMovesItsPortionsAndCanBeAddedAsNew() throws Exception {
        Food bread = food(uniqueName("bread"), 250);
        shareService.offer(bread, guest.getLogin(), null);
        loginAs(guest);
        Food copy = acceptFirst(false).food();
        diaryService.log(DAY, copy, 1, "piece", null);

        loginAs(cook);
        bread = foodService.find(bread.getId());
        bread.setPortions(List.of(new Portion("piece", "1 piece", 80.0)));
        bread = foodEditService.save(bread, Map.of(Nutrient.ENERGY, 200.0)).food();
        shareService.offer(bread, guest.getLogin(), null);
        loginAs(guest);
        acceptFirst(true);
        DiaryEntry entry = diaryService.findDay(DAY).getFirst();
        assertThat(entry.getGrams()).isEqualTo(80.0);
        assertThat(diaryService.totals(DAY, DAY).get(Nutrient.ENERGY)).isCloseTo(160, within(1e-6));

        loginAs(cook);
        shareService.offer(bread, guest.getLogin(), null);
        loginAs(guest);
        assertThat(acceptFirst(false).food().getId()).isNotEqualTo(copy.getId());
        assertThat(foodService.findAllForUser()).hasSize(2);
    }

    @Test
    void photosGoWithTheFoodOnce() throws Exception {
        Food cake = food(uniqueName("cake"), 400);
        ByteArrayOutputStream png = new ByteArrayOutputStream();
        ImageIO.write(new BufferedImage(8, 8, BufferedImage.TYPE_INT_RGB), "png", png);
        cake = foodService.addPhoto(cake, "cake.png", png.toByteArray());
        shareService.offer(cake, guest.getLogin(), null);
        loginAs(guest);
        Food copy = acceptFirst(false).food();
        assertThat(foodService.photos(copy)).hasSize(1);
        assertThat(copy.getPhoto()).isNotEqualTo(cake.getPhoto());

        loginAs(cook);
        shareService.offer(cake, guest.getLogin(), null);
        loginAs(guest);
        assertThat(foodService.photos(acceptFirst(true).food())).hasSize(1);
    }

    @Test
    void aMealGoesIntoTheDiaryOfTheDayPicked() throws Exception {
        Food rice = food(uniqueName("rice"), 130);
        Food curry = food(uniqueName("curry"), 110);
        DiaryEntry one = diaryService.log(DAY, rice, 2, "piece", "Lunch");
        DiaryEntry two = diaryService.log(DAY, curry, 200, null, "Lunch");
        diaryService.bundle(List.of(one, two), "Curry plate");
        shareService.offerMeal(List.of(one, two), "Lunch", guest.getLogin(), null);

        loginAs(guest);
        FoodShare share = shareService.received().getFirst();
        FoodShareService.Look look = shareService.look(share);
        assertThat(look.values().get(Nutrient.ENERGY)).isCloseTo(350, within(1e-6));
        assertThat(look.created()).isEqualTo(2);
        shareService.acceptMeal(share, DAY.plusDays(1), "Dinner", false);
        List<DiaryEntry> entries = diaryService.findDay(DAY.plusDays(1));
        assertThat(entries).hasSize(2).allMatch(e -> "Dinner".equals(e.getMealGroup()))
                .allMatch(e -> "Curry plate".equals(e.getBundleName()));
        assertThat(diaryService.totals(DAY.plusDays(1), DAY.plusDays(1)).get(Nutrient.ENERGY)).isCloseTo(350, within(1e-6));
        assertThat(diaryService.findDay(DAY)).isEmpty();
    }

    @Test
    void anOfferIsBetweenTwoUsers() throws Exception {
        Food tea = food(uniqueName("tea"), 1);
        assertThatThrownBy(() -> shareService.offer(tea, "nobody-" + uniqueName("x"), null))
                .isInstanceOf(FoodShareService.NoSuchUserException.class);
        assertThatThrownBy(() -> shareService.offer(tea, cook.getLogin(), null))
                .isInstanceOf(FoodShareService.NoSuchUserException.class);
        assertThat(shareService.people()).isEmpty();
        FoodShare share = shareService.offer(tea, guest.getLogin(), null);
        assertThat(shareService.people()).extracting(FoodShareService.Person::login).containsExactly(guest.getLogin());
        // not the sender's to accept, not a third user's to see
        assertThatThrownBy(() -> shareService.accept(share, false)).isInstanceOf(IllegalArgumentException.class);
        login();
        assertThatThrownBy(() -> shareService.look(share)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> shareService.withdraw(share)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> shareService.offer(tea, guest.getLogin(), null))
                .isInstanceOf(IllegalArgumentException.class);

        loginAs(guest);
        shareService.decline(shareService.received().getFirst());
        assertThat(shareService.received()).isEmpty();
        assertThat(foodService.findAllForUser()).isEmpty();
        loginAs(cook);
        assertThat(shareService.sent().getFirst().getStatus()).isEqualTo(ShareStatus.DECLINED);
        shareService.offer(tea, guest.getLogin(), null);
        shareService.withdraw(shareService.sent().getFirst());
        loginAs(guest);
        assertThat(shareService.countReceived()).isZero();
    }
}
