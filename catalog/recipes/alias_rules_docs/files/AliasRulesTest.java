package com.example.shortener.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.Locale;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** One test per rule in docs/aliases.md, so the guide and the code cannot drift apart. */
class AliasRulesTest {

    @Test
    void lengthIsThreeToThirtyTwo() {
        assertThat(Aliases.validate("abc")).isEqualTo("abc");
        assertThat(Aliases.validate("a".repeat(32))).hasSize(32);
        assertThatThrownBy(() -> Aliases.validate("ab")).isInstanceOf(InvalidAliasException.class);
        assertThatThrownBy(() -> Aliases.validate("a".repeat(33))).isInstanceOf(InvalidAliasException.class);
    }

    @ParameterizedTest
    @ValueSource(strings = {"promo_2026", "launch-2026", "2026-sale"})
    void lettersDigitsDashAndUnderscoreAreAllowed(String alias) {
        assertThat(Aliases.validate(alias)).isEqualTo(alias);
    }

    @ParameterizedTest
    @ValueSource(strings = {"-sale", "_sale"})
    void mustStartWithALetterOrDigit(String alias) {
        assertThatThrownBy(() -> Aliases.validate(alias)).isInstanceOf(InvalidAliasException.class);
    }

    @Test
    void everyReservedWordIsRefusedInAnyLetterCase() {
        for (String word : Aliases.RESERVED) {
            for (String variant : new String[] {word, word.toUpperCase(Locale.ROOT), capitalize(word)}) {
                assertThatThrownBy(() -> Aliases.validate(variant)).as(variant).isInstanceOf(InvalidAliasException.class);
            }
        }
    }

    @Test
    void aWordThatOnlyStartsLikeAReservedWordIsAllowed() {
        assertThat(Aliases.validate("apis")).isEqualTo("apis");
    }

    private static String capitalize(String word) {
        return Character.toUpperCase(word.charAt(0)) + word.substring(1);
    }
}
