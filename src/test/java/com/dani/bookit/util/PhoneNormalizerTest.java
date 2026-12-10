package com.dani.bookit.util;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class PhoneNormalizerTest {

    @Test
    void removesSpacesAndHyphens() {

        assertThat(PhoneNormalizer.normalize("600 123 456")).isEqualTo("600123456");
        assertThat(PhoneNormalizer.normalize("600-123-456")).isEqualTo("600123456");
        assertThat(PhoneNormalizer.normalize("600 - 123 - 456")).isEqualTo("600123456");
    }

    @Test
    void removesSpanishCountryPrefix() {

        assertThat(PhoneNormalizer.normalize("+34 600-123-456")).isEqualTo("600123456");
        assertThat(PhoneNormalizer.normalize("+34600123456")).isEqualTo("600123456");
    }

    @Test
    void keepsOtherInternationalPrefixes() {

        assertThat(PhoneNormalizer.normalize("+1 555-0100")).isEqualTo("+15550100");
        assertThat(PhoneNormalizer.normalize("0034 600 123 456")).isEqualTo("0034600123456");
    }

    @Test
    void returnsNullForNull() {

        assertThat(PhoneNormalizer.normalize(null)).isNull();
    }

    @Test
    void returnsEmptyForBlank() {

        assertThat(PhoneNormalizer.normalize("")).isEmpty();
        assertThat(PhoneNormalizer.normalize("   ")).isEmpty();
    }

    @Test
    void isIdempotent() {

        String once = PhoneNormalizer.normalize("+34 600-123-456");
        assertThat(PhoneNormalizer.normalize(once)).isEqualTo(once);
    }

}
