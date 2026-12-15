package com.github.enerccio.nomd.domain.service.impl;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/** Which of the photos sent the model keeps with a piece of cookware. */
class CookwarePhotosOfTest {

    private static final List<Map.Entry<String, byte[]>> SENT = List.of(Map.entry("a.jpg", new byte[]{1}),
            Map.entry("b.jpg", new byte[]{2}), Map.entry("c.jpg", new byte[]{3}));

    @Test
    void theNumbersNamedAreKeptInTheirOrder() {
        assertThat(DiaryAssistantServiceImpl.photosOf(SENT, "3, 1").stream().map(Map.Entry::getKey))
                .containsExactly("c.jpg", "a.jpg");
        assertThat(DiaryAssistantServiceImpl.photosOf(SENT, "2;2").stream().map(Map.Entry::getKey))
                .containsExactly("b.jpg");
    }

    @Test
    void noneOrNoneValidKeepsAll() {
        assertThat(DiaryAssistantServiceImpl.photosOf(SENT, null)).hasSize(3);
        assertThat(DiaryAssistantServiceImpl.photosOf(SENT, "7, x")).hasSize(3);
    }
}
