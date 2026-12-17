package com.velaris.pms.service;

import java.text.Normalizer;
import java.util.Locale;

/**
 * Compares last names the way a guest would type them:
 * "Müller" = "muller" = "MULLER", "O'Brien" = "obrien", "de Vries" = "devries".
 */
public final class NameMatcher {

    private NameMatcher() {
    }

    public static boolean sameName(String expected, String typed) {
        if (expected == null || typed == null) {
            return false;
        }
        String a = normalize(expected);
        return !a.isEmpty() && a.equals(normalize(typed));
    }

    static String normalize(String name) {
        String withoutAccents = Normalizer.normalize(name, Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "");          // remove accents: ü -> u, é -> e
        return withoutAccents.toLowerCase(Locale.ROOT)
                .replaceAll("[^a-z]", "");          // keep letters only
    }
}
