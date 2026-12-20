package io.github.rmayen.lockbox.logic;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Optional;
import org.junit.jupiter.api.Test;

class StartRulesTest {

    @Test
    void openingNeedsAPathAndAPassword() {
        assertTrue(StartRules.problem(false, " ", "x", "").isPresent());
        assertTrue(StartRules.problem(false, "a.lockbox", "", "").isPresent());
        assertEquals(Optional.empty(), StartRules.problem(false, "a.lockbox", "x", ""));
    }

    @Test
    void creatingNeedsALongPasswordTypedTwice() {
        assertTrue(StartRules.problem(true, "a.lockbox", "elevenchars", "elevenchars").isPresent());
        assertTrue(StartRules.problem(true, "a.lockbox", "twelve chars", "twelve charz").isPresent());
        assertEquals(Optional.empty(), StartRules.problem(true, "a.lockbox", "twelve chars", "twelve chars"));
    }

    @Test
    void refusesHalfOfASurrogatePair() {
        String broken = "twelve chars" + (char) 0xD83D;
        assertTrue(StartRules.problem(true, "a.lockbox", broken, broken).isPresent());
        assertEquals(Optional.empty(), StartRules.problem(true, "a.lockbox", "twelve chars 🔑", "twelve chars 🔑"));
    }
}
