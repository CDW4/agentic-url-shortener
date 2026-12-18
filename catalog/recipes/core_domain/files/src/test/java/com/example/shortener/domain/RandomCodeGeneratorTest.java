package com.example.shortener.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.HashSet;
import java.util.Set;
import org.junit.jupiter.api.Test;

class RandomCodeGeneratorTest {

    private final RandomCodeGenerator generator = new RandomCodeGenerator();

    @Test
    void producesBase62CodesOfRequestedLength() {
        String code = generator.next(9);
        assertThat(code).hasSize(9);
        assertThat(code.chars()).allMatch(c -> RandomCodeGenerator.ALPHABET.indexOf(c) >= 0);
    }

    @Test
    void codesAreNotRepeatedInPractice() {
        Set<String> seen = new HashSet<>();
        for (int i = 0; i < 1000; i++) {
            seen.add(generator.next(7));
        }
        assertThat(seen).hasSize(1000);
    }

    @Test
    void rejectsNonPositiveLength() {
        assertThatThrownBy(() -> generator.next(0)).isInstanceOf(IllegalArgumentException.class);
    }
}
