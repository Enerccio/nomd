package com.github.enerccio.nomd.domain;

import com.github.enerccio.nomd.domain.repository.TypoCorrection;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/** The choice of the word a mistyped one meant. */
class TypoCorrectionTest {

    @Test
    void oneMistakeFindsTheCommonestCloseWord() {
        Map<String, Integer> words = Map.of("pancake", 3500, "pancakes", 2000, "panettone", 3500, "pane", 3700);
        // a letter swapped, missing, extra, wrong
        assertThat(TypoCorrection.correct("pancaek", words)).isEqualTo("pancake");
        assertThat(TypoCorrection.correct("pancke", words)).isEqualTo("pancake");
        assertThat(TypoCorrection.correct("panncake", words)).isEqualTo("pancake");
        assertThat(TypoCorrection.correct("pancame", words)).isEqualTo("pancake");
        // among words as close, the one more foods have
        assertThat(TypoCorrection.correct("tomatp", Map.of("tomato", 900, "tomate", 50))).isEqualTo("tomato");
        // too far
        assertThat(TypoCorrection.correct("pnckae", words)).isNull();
    }

    @Test
    void longWordsMayHaveTwoMistakes() {
        Map<String, Integer> words = Map.of("strawberry", 800, "strawberries", 300);
        assertThat(TypoCorrection.correct("strawbery", words)).isEqualTo("strawberry");
        assertThat(TypoCorrection.correct("starwbery", words)).isEqualTo("strawberry");
        assertThat(TypoCorrection.correct("chese", Map.of("cheese", 900))).isEqualTo("cheese");
        assertThat(TypoCorrection.correct("chse", Map.of("cheese", 900))).isNull();
    }

    @Test
    void shortWordsAndNumbersStay() {
        assertThat(TypoCorrection.correctable("egg")).isFalse();
        assertThat(TypoCorrection.correctable("1.5l")).isFalse();
        assertThat(TypoCorrection.correctable("1kg2")).isFalse();
        assertThat(TypoCorrection.correctable("milk")).isTrue();
        assertThat(TypoCorrection.candidatePrefixes("oancake")).containsExactly("oa", "ao");
        assertThat(TypoCorrection.candidatePrefixes("aardvark")).containsExactly("aa");
    }
}
