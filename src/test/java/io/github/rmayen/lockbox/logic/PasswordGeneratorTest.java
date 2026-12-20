package io.github.rmayen.lockbox.logic;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashSet;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

class PasswordGeneratorTest {

    private final PasswordGenerator generator = new PasswordGenerator();

    private static boolean uses(String password, String kind) {
        return password.chars().anyMatch(c -> kind.indexOf(c) >= 0);
    }

    @ParameterizedTest
    @CsvSource({"true,true,true,true", "true,false,false,false", "false,true,false,false",
        "false,false,true,false", "false,false,false,true", "true,false,true,false"})
    void usesExactlyTheChosenKinds(boolean lower, boolean upper, boolean digits, boolean symbols) {
        for (int i = 0; i < 200; i++) {
            String password = generator.generate(new GeneratorOptions(8, lower, upper, digits, symbols));
            assertEquals(lower, uses(password, PasswordGenerator.LOWERCASE));
            assertEquals(upper, uses(password, PasswordGenerator.UPPERCASE));
            assertEquals(digits, uses(password, PasswordGenerator.DIGITS));
            assertEquals(symbols, uses(password, PasswordGenerator.SYMBOLS));
        }
    }

    @ParameterizedTest
    @ValueSource(ints = {8, 20, 64})
    void hasTheChosenLength(int length) {
        assertEquals(length, generator.generate(new GeneratorOptions(length, true, true, true, true)).length());
    }

    @Test
    void canProduceEveryCharacterAndDoesNotRepeatPasswords() {
        Set<Integer> seen = new HashSet<>();
        Set<String> passwords = new HashSet<>();
        for (int i = 0; i < 1000; i++) {
            String password = generator.generate(GeneratorOptions.DEFAULT);
            password.chars().forEach(seen::add);
            assertTrue(passwords.add(password));
        }
        assertEquals(26 + 26 + 10 + PasswordGenerator.SYMBOLS.length(), seen.size());
    }

    @Test
    void refusesOptionsThatCannotWork() {
        assertThrows(IllegalArgumentException.class, () -> new GeneratorOptions(20, false, false, false, false));
        assertThrows(IllegalArgumentException.class, () -> new GeneratorOptions(7, true, true, true, true));
        assertThrows(IllegalArgumentException.class, () -> new GeneratorOptions(65, true, true, true, true));
    }
}
