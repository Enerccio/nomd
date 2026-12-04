package com.github.enerccio.nomd.ui.components.food;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class EanTest {

    @Test
    void ean13HasItsGuardsAndWidth() {
        String modules = Ean.modules("4006381333931");
        assertThat(modules).hasSize(95).startsWith("101").endsWith("101");
        assertThat(modules.substring(45, 50)).isEqualTo("01010");
        // first digit 4: parity LGLLGG; the second digit 0 in L is 0001101
        assertThat(modules.substring(3, 10)).isEqualTo("0001101");
        // the third digit 0 in G is 0100111
        assertThat(modules.substring(10, 17)).isEqualTo("0100111");
    }

    @Test
    void upcAndEan8AndOthers() {
        assertThat(Ean.modules("036000291452")).isEqualTo(Ean.modules("0036000291452"));
        assertThat(Ean.modules("96385074")).hasSize(67);
        assertThat(Ean.modules("12345")).isNull();
        assertThat(Ean.svg("12345")).isNull();
        assertThat(Ean.svg("4006381333931")).startsWith("<svg").contains("4006381333931");
    }
}
