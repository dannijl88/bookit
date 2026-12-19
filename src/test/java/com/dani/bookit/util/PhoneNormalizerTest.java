package com.dani.bookit.util;

import com.dani.bookit.exceptions.InvalidPhoneException;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class PhoneNormalizerTest {

    @Test
    void normalizesSpanishNumbersToInternationalFormat() {
        assertThat(PhoneNormalizer.normalize("600 123 456")).isEqualTo("+34600123456");
        assertThat(PhoneNormalizer.normalize("600-123-456")).isEqualTo("+34600123456");
        assertThat(PhoneNormalizer.normalize("600.123.456")).isEqualTo("+34600123456");
        assertThat(PhoneNormalizer.normalize("600 - 123 - 456")).isEqualTo("+34600123456");
        assertThat(PhoneNormalizer.normalize("712345678")).isEqualTo("+34712345678");
        assertThat(PhoneNormalizer.normalize("812345678")).isEqualTo("+34812345678");
        assertThat(PhoneNormalizer.normalize("912345678")).isEqualTo("+34912345678");
    }

    @Test
    void keepsInternationalPrefixAndUnifiesSpanishPrefixes() {
        assertThat(PhoneNormalizer.normalize("+34 600-123-456")).isEqualTo("+34600123456");
        assertThat(PhoneNormalizer.normalize("+34600123456")).isEqualTo("+34600123456");
        assertThat(PhoneNormalizer.normalize("0034 600 123 456")).isEqualTo("+34600123456");
        assertThat(PhoneNormalizer.normalize("0034600123456")).isEqualTo("+34600123456");
    }

    @Test
    void acceptsInternationalNumbersWithEightToFifteenDigits() {
        assertThat(PhoneNormalizer.normalize("+1 555-0100")).isEqualTo("+15550100");
        assertThat(PhoneNormalizer.normalize("+44 20.7946.0958")).isEqualTo("+442079460958");
        assertThat(PhoneNormalizer.normalize("+123456789012345"))
                .isEqualTo("+123456789012345");
    }

    @Test
    void rejectsLettersAndUnsupportedCharacters() {
        for (String invalid : new String[]{
                "60012345a", "+1 555 CALL", "teléfono", "600/123/456",
                "(600) 123 456", "+34 600 123 456 ext 2"}) {
            assertThatThrownBy(() -> PhoneNormalizer.normalize(invalid))
                    .as("phone %s", invalid)
                    .isInstanceOf(InvalidPhoneException.class)
                    .hasFieldOrPropertyWithValue("code", "INVALID_PHONE");
        }
    }

    @Test
    void rejectsWrongLengthsAndUnsupportedPrefixes() {
        for (String invalid : new String[]{
                "60012345", "6001234567", "123456789", "512345678",
                "+34 123456789", "0034 600 123", "+", "+1234567",
                "+1234567890123456", "0044 20 7946 0958", "0033 600123456",
                "+34 600 123 456 7"}) {
            assertThatThrownBy(() -> PhoneNormalizer.normalize(invalid))
                    .as("phone %s", invalid)
                    .isInstanceOf(InvalidPhoneException.class)
                    .hasFieldOrPropertyWithValue("code", "INVALID_PHONE");
        }
    }

    @Test
    void rejectsBlankAndNullWhenExplicitlyValidated() {
        assertThat(PhoneNormalizer.normalize(null)).isNull();
        assertThat(PhoneNormalizer.isValid(null)).isFalse();
        for (String invalid : new String[]{"", "   ", "\u00A0"}) {
            assertThat(PhoneNormalizer.isValid(invalid)).isFalse();
            assertThatThrownBy(() -> PhoneNormalizer.normalizeOrThrow(invalid))
                    .isInstanceOf(InvalidPhoneException.class);
        }
        assertThatThrownBy(() -> PhoneNormalizer.normalizeOrThrow(null))
                .isInstanceOf(InvalidPhoneException.class);
    }

    @Test
    void isValidMatchesTheSameRules() {
        assertThat(PhoneNormalizer.isValid("600 123 456")).isTrue();
        assertThat(PhoneNormalizer.isValid("+34 600-123-456")).isTrue();
        assertThat(PhoneNormalizer.isValid("0034 600 123 456")).isTrue();
        assertThat(PhoneNormalizer.isValid("+44 20 7946 0958")).isTrue();
        assertThat(PhoneNormalizer.isValid("60012345a")).isFalse();
        assertThat(PhoneNormalizer.isValid("123456789")).isFalse();
    }

    @Test
    void isIdempotent() {
        String once = PhoneNormalizer.normalize("+34 600-123-456");
        assertThat(PhoneNormalizer.normalize(once)).isEqualTo(once);
        String international = PhoneNormalizer.normalize("+1 555-0100");
        assertThat(PhoneNormalizer.normalize(international)).isEqualTo(international);
    }

}
