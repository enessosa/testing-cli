package de.enessosa.testing;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import org.junit.jupiter.api.Test;

class EnvFileTest {

    @Test
    void parsesValuesQuotesAndComments() {
        assertThat(EnvFile.parse(List.of("# K=x", "A=1", "export B=\"x # y\"", "C='z' # c", "D=v # c", "E=a#b",
            "F=", "G=x=y"))).containsExactly(
            java.util.Map.entry("A", "1"), java.util.Map.entry("B", "x # y"), java.util.Map.entry("C", "z"),
            java.util.Map.entry("D", "v"), java.util.Map.entry("E", "a#b"), java.util.Map.entry("F", ""),
            java.util.Map.entry("G", "x=y"));
    }
}
