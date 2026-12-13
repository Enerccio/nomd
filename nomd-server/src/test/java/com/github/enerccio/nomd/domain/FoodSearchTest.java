package com.github.enerccio.nomd.domain;

import com.github.enerccio.nomd.domain.model.impl.Food;
import com.github.enerccio.nomd.domain.repository.FoodTextQuery;
import com.github.enerccio.nomd.domain.service.FoodService;
import com.github.enerccio.nomd.test.NomdTestBase;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/** The full-text search of foods (the FTS5 index kept by triggers) and the candidates for matching. */
class FoodSearchTest extends NomdTestBase {

    @Autowired
    private FoodService foodService;

    @Autowired
    private com.github.enerccio.nomd.domain.service.DiaryEntryService diaryService;

    /** A word no other test's food has, so a test sees only its own foods. */
    private static String tag() {
        return "q" + UUID.randomUUID().toString().substring(0, 8);
    }

    private Food shared(String name, String... aliases) throws Exception {
        Food food = new Food();
        food.setName(name);
        food.setSource("test");
        food.setSourceId(UUID.randomUUID().toString());
        food.setAliases(List.of(aliases));
        return foodService.saveShared(food);
    }

    @Test
    void wordsMatchAsPrefixesWithoutDiacritics() throws Exception {
        loginAdmin();
        String tag = tag();
        Food ham = shared(tag + " Šunka jakost 91", "ham");
        Food rice = shared(tag + " Rice, white, short-grain, cooked");
        Food pudding = shared(tag + " Pudding", "rice pudding");

        // every word, as the start of a word; diacritics and case do not matter
        assertThat(foodService.search(tag + " sunk", 10)).extracting(Food::getId).containsExactly(ham.getId());
        assertThat(foodService.search(tag + " short grain", 10)).extracting(Food::getId).containsExactly(rice.getId());
        // aliases count; a word in the name ranks above the same word in an alias
        assertThat(foodService.search(tag + " rice", 10)).extracting(Food::getId)
                .containsExactly(rice.getId(), pudding.getId());
        // the inside of a word is not a match (not even when no food has every word)
        assertThat(foodService.search(tag() + " unka", 10)).isEmpty();
        // punctuation only: no words, the old containment search
        assertThat(foodService.search("\"*()", 10)).isEmpty();
    }

    @Test
    void withoutAFoodOfEveryWordTheMostWordsComeFirst() throws Exception {
        loginAdmin();
        String tag = tag();
        Food mix = shared(tag + " protein pancake mix");
        Food pancake = shared(tag + " pancake");
        Food appleJuice = shared(tag + " apple juice");

        // no food has the made-up word (as "high" in "emma high protein pancake"): those with every other word
        String missing = tag();
        assertThat(foodService.search(tag + " " + missing + " protein pancake", 10)).extracting(Food::getId)
                .containsExactly(mix.getId());
        assertThat(foodService.searchShared(tag + " " + missing + " protein pancake", 10)).extracting(Food::getId)
                .containsExactly(mix.getId());
        assertThat(foodService.search(tag + " pancake pizza", 10)).extracting(Food::getId)
                .containsExactlyInAnyOrder(mix.getId(), pancake.getId());
        // the omission that leaves the fewest foods comes first: "apple" (one food) before "protein" (two)
        Food proteinJuice = shared(tag + " protein juice");
        assertThat(foodService.search(tag + " protein apple", 10)).extracting(Food::getId)
                .hasSize(3).startsWith(appleJuice.getId()).contains(mix.getId(), proteinJuice.getId());
        // not even all but one: those with any word, the best first
        assertThat(foodService.search(tag + " " + tag() + " " + tag(), 10)).extracting(Food::getId).hasSize(4);
        // a food with every word: only those
        assertThat(foodService.search(tag + " protein pancake", 10)).extracting(Food::getId)
                .containsExactly(mix.getId());
    }

    @Test
    void aBarcodeFindsItsFood() throws Exception {
        loginAdmin();
        String tag = tag();
        String code = String.valueOf(4000000000000L + Math.abs(UUID.randomUUID().getMostSignificantBits() % 999999999L));
        Food food = new Food();
        food.setName(tag + " oat drink");
        food.setSource("test");
        food.setSourceId(UUID.randomUUID().toString());
        food.setBarcodes(List.of(code));
        food = foodService.saveShared(food);

        assertThat(foodService.search(code, 10)).extracting(Food::getId).containsExactly(food.getId());
        assertThat(foodService.searchShared(code.substring(0, 4) + " " + code.substring(4), 10))
                .extracting(Food::getId).containsExactly(food.getId());
    }

    @Test
    void ownFoodsComeFirstAndOthersStayHidden() throws Exception {
        loginAdmin();
        String tag = tag();
        Food shared = shared(tag + " bread, white");
        login();
        Food own = new Food();
        own.setName(tag + " bread, from the bakery");
        own = foodService.save(own);
        // names as good: the own one first
        assertThat(foodService.search(tag + " bread", 10)).extracting(Food::getId).containsExactly(own.getId(), shared.getId());
        // a name that is the text before one that says what kind
        Food sourdough = new Food();
        sourdough.setName(tag + " bread sourdough");
        sourdough = foodService.save(sourdough);
        assertThat(foodService.search(tag + " bread", 10)).extracting(Food::getId)
                .containsExactly(own.getId(), shared.getId(), sourdough.getId());
        // candidates for matching are shared foods only: the reference databases' first, then the shared foods made
        // here (any word counts, so other tests' breads come too)
        assertThat(foodService.findSharedCandidates(tag + " bread", 50)).extracting(Food::getId)
                .contains(shared.getId()).doesNotContain(own.getId());
        // the food database: shared foods with every word, none for a text without words
        assertThat(foodService.searchShared(tag + " bread", 10)).extracting(Food::getId).containsExactly(shared.getId());
        assertThat(foodService.searchShared("\"*()", 10)).isEmpty();

        login();
        assertThat(foodService.search(tag + " bread", 10)).extracting(Food::getId).containsExactly(shared.getId());
    }

    @Test
    void theIndexFollowsChanges() throws Exception {
        loginAdmin();
        String tag = tag();
        String old = tag();
        Food food = shared(old + " apple");
        food.setName(tag + " pear");
        food = foodService.saveShared(food);
        // the old name's own word is gone (no food has it at all)
        assertThat(foodService.search(old, 10)).isEmpty();
        assertThat(foodService.search(tag + " pear", 10)).extracting(Food::getId).containsExactly(food.getId());

        food.setAliases(List.of("Birne"));
        food = foodService.saveShared(food);
        assertThat(foodService.search(tag + " birne", 10)).extracting(Food::getId).containsExactly(food.getId());

        foodService.delete(food, false);
        assertThat(foodService.search(tag + " pear", 10)).isEmpty();
    }

    @Test
    void candidatesShareAnyWordBestFirst() throws Exception {
        loginAdmin();
        String tag = tag();
        Food exact = shared(tag + " Rice, white, short-grain, cooked, unenriched");
        Food raw = shared(tag + " Rice, white, short-grain, raw");
        Food brown = shared(tag + " Rice, brown, long-grain, cooked");
        Food other = shared(tag + " Bread, white");

        List<Food> candidates = foodService.findSharedCandidates(tag + " Rice, White, Short-Grain, Cooked, Unenriched", 10);
        assertThat(candidates).extracting(Food::getId).startsWith(exact.getId())
                .contains(raw.getId(), brown.getId(), other.getId());
        assertThat(candidates.indexOf(raw)).isLessThan(candidates.indexOf(other));
    }

    @Test
    void queriesAreNeverSyntax() {
        assertThat(FoodTextQuery.of("Šunka \"91\" OR (NEAR*)", FoodTextQuery.Mode.ALL))
                .isEqualTo("\"sunka\"* \"91\"* \"or\"* \"near\"*");
        assertThat(FoodTextQuery.of("a-b, a", FoodTextQuery.Mode.ANY)).isEqualTo("\"a\" OR \"a\"* OR \"b\" OR \"b\"*");
        assertThat(FoodTextQuery.of(" ,; ", FoodTextQuery.Mode.ANY)).isNull();
    }

    @Test
    void aMistypedWordIsCorrected() throws Exception {
        loginAdmin();
        String tag = tag();
        // a made-up word, so other tests' foods are not candidates
        StringBuilder letters = new StringBuilder("zq");
        tag.substring(1, 7).chars().forEach(c -> letters.append((char) ('a' + c % 26)));
        if (letters.charAt(4) == letters.charAt(5)) {
            // the two letters swapped must differ, or the typo is the word itself
            letters.setCharAt(5, (char) ('a' + (letters.charAt(5) - 'a' + 1) % 26));
        }
        String word = letters + "berry";
        Food food = shared(tag + " " + word + " jam");
        String typo = word.substring(0, 4) + word.charAt(5) + word.charAt(4) + word.substring(6);

        assertThat(foodService.correctTypos(tag + " " + typo + " jam")).isEqualTo(tag + " " + word + " jam");
        assertThat(foodService.search(tag + " " + typo + " jam", 10)).extracting(Food::getId)
                .containsExactly(food.getId());
        FoodService.SharedSearch found = foodService.searchSharedCorrected(tag + " " + typo, 10);
        assertThat(found.foods()).extracting(Food::getId).containsExactly(food.getId());
        assertThat(found.corrected()).isEqualTo(tag + " " + word);
        // words that find foods stay
        assertThat(foodService.correctTypos(tag + " " + word)).isNull();
        assertThat(foodService.searchSharedCorrected(tag + " " + word, 10).corrected()).isNull();
    }

    @Test
    void aPluralFindsTheSingular() throws Exception {
        loginAdmin();
        String tag = tag();
        Food mix = shared(tag + " protein pancake mix");
        Food berry = shared(tag + " Strawberry");
        Food tomato = shared(tag + " Tomato, raw");
        Food glass = shared(tag + " glass noodles");

        assertThat(foodService.search(tag + " protein pancakes", 10)).extracting(Food::getId).containsExactly(mix.getId());
        assertThat(foodService.search(tag + " strawberries", 10)).extracting(Food::getId).containsExactly(berry.getId());
        assertThat(foodService.search(tag + " tomatoes", 10)).extracting(Food::getId).containsExactly(tomato.getId());
        assertThat(foodService.search(tag + " glass", 10)).extracting(Food::getId).containsExactly(glass.getId());
        assertThat(FoodTextQuery.of("pancakes glass hummus 2s", FoodTextQuery.Mode.ALL))
                .isEqualTo("\"pancake\"* \"glass\"* \"hummus\"* \"2s\"*");
        assertThat(FoodTextQuery.of("oats", FoodTextQuery.Mode.ANY)).isEqualTo("\"oats\" OR \"oat\"*");
    }

    private Food own(String name, java.time.LocalDate made) throws Exception {
        Food food = new Food();
        food.setName(name);
        food.setCreation(java.util.Date.from(made.atStartOfDay(java.time.ZoneId.systemDefault()).toInstant()));
        return foodService.save(food);
    }

    @Test
    void amongMatchesAsGoodTheLatestUsedComesFirst() throws Exception {
        login();
        String tag = tag();
        // recipes of a dated name: the newest first, though its name ranks no better
        Food older = own(tag + " chili 2026-11-03", java.time.LocalDate.of(2026, 11, 3));
        Food newer = own(tag + " chili 2026-11-20", java.time.LocalDate.of(2026, 11, 20));
        assertThat(foodService.search(tag + " chili", 10)).extracting(Food::getId)
                .containsExactly(newer.getId(), older.getId());

        // logged after the newer one was made: the older comes first
        diaryService.log(java.time.LocalDate.of(2026, 11, 25), older, 100, null, null);
        assertThat(foodService.search(tag + " chili", 10)).extracting(Food::getId)
                .containsExactly(older.getId(), newer.getId());

        // the name that is the text comes before one used later
        Food egg = own(tag + " egg", java.time.LocalDate.of(2026, 1, 1));
        Food spread = own(tag + " eggplant spread", java.time.LocalDate.of(2026, 11, 30));
        assertThat(foodService.search(tag + " egg", 10)).extracting(Food::getId)
                .containsExactly(egg.getId(), spread.getId());
    }
}
