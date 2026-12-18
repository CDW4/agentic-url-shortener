package com.example.shortener.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class AliasesTest {

    @ParameterizedTest
    @ValueSource(strings = {"abc", "Promo-2026", "a_b_c", "abcdefghijklmnopqrstuvwxyz012345"})
    void acceptsValidAliases(String alias) {
        assertThat(Aliases.validate(alias)).isEqualTo(alias);
        assertThat(Aliases.isValidCode(alias)).isTrue();
    }

    @ParameterizedTest
    @ValueSource(strings = {"ab", "-abc", "has space", "abcdefghijklmnopqrstuvwxyz0123456", "a/b", "../etc"})
    void rejectsBadShape(String alias) {
        assertThatThrownBy(() -> Aliases.validate(alias)).isInstanceOf(InvalidAliasException.class);
        assertThat(Aliases.isValidCode(alias)).isFalse();
    }

    @ParameterizedTest
    @ValueSource(strings = {"api", "ACTUATOR", "docs"})
    void rejectsReservedWords(String alias) {
        assertThatThrownBy(() -> Aliases.validate(alias))
                .isInstanceOf(InvalidAliasException.class)
                .hasMessageContaining("reserved");
    }

    @org.junit.jupiter.api.Test
    void rejectsNull() {
        assertThatThrownBy(() -> Aliases.validate(null)).isInstanceOf(InvalidAliasException.class);
        assertThat(Aliases.isValidCode(null)).isFalse();
    }
}
