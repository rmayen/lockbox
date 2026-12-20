package io.github.rmayen.lockbox.logic;

import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.List;

/** Makes random passwords that contain every chosen kind of character. */
public final class PasswordGenerator {

    static final String LOWERCASE = "abcdefghijklmnopqrstuvwxyz";
    static final String UPPERCASE = "ABCDEFGHIJKLMNOPQRSTUVWXYZ";
    static final String DIGITS = "0123456789";
    static final String SYMBOLS = "!@#$%^&*()-_=+[]{};:,.?";

    private final SecureRandom random = new SecureRandom();

    public String generate(GeneratorOptions options) {
        List<String> kinds = new ArrayList<>();
        if (options.lowercase()) {
            kinds.add(LOWERCASE);
        }
        if (options.uppercase()) {
            kinds.add(UPPERCASE);
        }
        if (options.digits()) {
            kinds.add(DIGITS);
        }
        if (options.symbols()) {
            kinds.add(SYMBOLS);
        }
        String alphabet = String.join("", kinds);

        // Starting over when a kind is missing keeps every acceptable password equally likely.
        // Forcing one of each into fixed places would not.
        String password;
        do {
            password = randomText(alphabet, options.length());
        } while (!containsEveryKind(password, kinds));
        return password;
    }

    private String randomText(String alphabet, int length) {
        StringBuilder text = new StringBuilder(length);
        for (int i = 0; i < length; i++) {
            text.append(alphabet.charAt(random.nextInt(alphabet.length())));
        }
        return text.toString();
    }

    private static boolean containsEveryKind(String password, List<String> kinds) {
        return kinds.stream().allMatch(kind -> password.chars().anyMatch(c -> kind.indexOf(c) >= 0));
    }
}
