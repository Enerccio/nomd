package com.github.enerccio.nomd.domain;

import com.github.enerccio.nomd.domain.collections.Nutrient;
import com.github.enerccio.nomd.domain.importer.ImportedFood;
import com.github.enerccio.nomd.domain.reference.ReferenceStore;
import com.github.enerccio.nomd.domain.repository.FoodTextQuery;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/** The translated names in a reference database's file: kept, searched, carried over to a newer release. */
class ReferenceTranslationTest {

    @TempDir
    Path folder;

    private ReferenceStore store;

    @BeforeEach
    void store() {
        store = new ReferenceStore();
        store.setFolder(folder);
    }

    @AfterEach
    void close() {
        store.destroy();
    }

    private static ImportedFood food(String id, String name) {
        return new ImportedFood("test", id, name, List.of(), null, null, List.of(), Map.of(Nutrient.ENERGY, 50.0));
    }

    private void write(ImportedFood... foods) throws Exception {
        try (ReferenceStore.Writer writer = store.create("test")) {
            for (ImportedFood food : foods) {
                writer.add(food);
            }
            writer.commit();
        }
    }

    private Map<Long, String> rows(String... names) throws Exception {
        List<ReferenceStore.Name> todo = store.untranslated("test", "sk", 0, 100);
        Map<Long, String> rows = new java.util.HashMap<>();
        for (int i = 0; i < names.length; i++) {
            rows.put(todo.get(i).id(), names[i]);
        }
        return rows;
    }

    @Test
    void translatedNamesAreKeptAndFound() throws Exception {
        write(food("1", "Carrots, raw"), food("2", "Potatoes, boiled"), food("3", "Onions, raw"));
        assertThat(store.untranslated("test", "sk", 0, 100)).extracting(ReferenceStore.Name::name)
                .containsExactly("Carrots, raw", "Potatoes, boiled", "Onions, raw");

        assertThat(store.saveTranslations("test", "sk", rows("Mrkva, surová", "Zemiaky, varené"))).isEqualTo(2);

        assertThat(store.untranslated("test", "sk", 0, 100)).extracting(ReferenceStore.Name::name).containsExactly("Onions, raw");
        assertThat(store.untranslated("test", "cs", 0, 100)).hasSize(3);
        assertThat(store.translationCounts("test")).containsEntry("sk", 2L);
        assertThat(store.find("test", "1").names()).containsEntry("sk", "Mrkva, surová");
        assertThat(store.find("test", "3").names()).isEmpty();
        // found by the translated name (diacritics do not matter) and still by the original one
        assertThat(store.search(FoodTextQuery.of("mrkva", FoodTextQuery.Mode.ALL), 10)).extracting(ImportedFood::sourceId)
                .containsExactly("1");
        assertThat(store.search(FoodTextQuery.of("varene zemiaky", FoodTextQuery.Mode.ALL), 10))
                .extracting(ImportedFood::sourceId).containsExactly("2");
        assertThat(store.search(FoodTextQuery.of("carrots", FoodTextQuery.Mode.ALL), 10)).extracting(ImportedFood::sourceId)
                .containsExactly("1");

        // a translation again replaces the old one, in the index too
        long carrot = store.untranslated("test", "cs", 0, 1).getFirst().id();
        store.saveTranslations("test", "sk", Map.of(carrot, "Mrkva surová"));
        assertThat(store.find("test", "1").names()).containsEntry("sk", "Mrkva surová");
        assertThat(store.translationCounts("test")).containsEntry("sk", 2L);
    }

    @Test
    void aNewerReleaseKeepsTheNamesOfFoodsThatDidNotChange() throws Exception {
        write(food("1", "Carrots, raw"), food("2", "Potatoes, boiled"));
        store.saveTranslations("test", "sk", rows("Mrkva, surová", "Zemiaky, varené"));

        // the potatoes are renamed in the new release, a food is added
        ReferenceStore.Writer writer = store.create("test");
        writer.add(food("1", "Carrots, raw"));
        writer.add(food("2", "Potatoes, boiled in salted water"));
        writer.add(food("4", "Leeks, raw"));
        writer.commit();
        writer.close();

        assertThat(writer.keptTranslations()).isEqualTo(1);
        assertThat(store.find("test", "1").names()).containsEntry("sk", "Mrkva, surová");
        assertThat(store.find("test", "2").names()).isEmpty();
        assertThat(store.untranslated("test", "sk", 0, 100)).extracting(ReferenceStore.Name::sourceId)
                .containsExactly("2", "4");
        assertThat(store.search(FoodTextQuery.of("mrkva", FoodTextQuery.Mode.ALL), 10)).hasSize(1);
    }

    @Test
    void theCursorSkipsWhatWasAlreadyTried() throws Exception {
        write(food("1", "A"), food("2", "B"), food("3", "C"));
        List<ReferenceStore.Name> first = store.untranslated("test", "sk", 0, 2);
        assertThat(first).extracting(ReferenceStore.Name::sourceId).containsExactly("1", "2");
        assertThat(store.untranslated("test", "sk", first.getLast().id(), 2)).extracting(ReferenceStore.Name::sourceId)
                .containsExactly("3");
    }
}
