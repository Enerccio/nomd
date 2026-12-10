package com.github.enerccio.nomd.domain.repository;

import java.util.Map;

/**
 * Corrects a mistyped search word to a word of the foods' index: within one typing mistake (a letter wrong, missing,
 * extra, or two neighbours swapped), two for a word of {@value #TWO_MISTAKES_FROM} letters or more, the closest first and
 * among words as close the one the most foods have (the likeliest meant). A word some foods have is corrected only
 * when the close word is {@value #COMMONER} times as common (a database's own typo beside the real word). Words of
 * {@value #MIN_LENGTH} letters or less and words with digits are not corrected: nearly anything is one mistake away
 * from them.
 */
public final class TypoCorrection {

    /** The shortest word corrected has one letter more. */
    public static final int MIN_LENGTH = 3;

    /**
     * How many times more foods the close word must have than the word typed, when some have that one too (the
     * databases have their own typos).
     */
    public static final int COMMONER = 50;

    /** From this length two mistakes are allowed. */
    public static final int TWO_MISTAKES_FROM = 8;

    private TypoCorrection() {
    }

    /** Whether the word may be corrected at all. */
    public static boolean correctable(String word) {
        return word != null && word.length() > MIN_LENGTH && word.chars().noneMatch(Character::isDigit);
    }

    /**
     * The prefixes whose index words are the candidates of a word: its first two letters, and the two swapped (a slip of
     * the first two keys).
     */
    public static String[] candidatePrefixes(String word) {
        String first = word.substring(0, 2);
        String swapped = "" + word.charAt(1) + word.charAt(0);
        return first.equals(swapped) ? new String[]{first} : new String[]{first, swapped};
    }

    /**
     * The candidate closest to the word, the one the most foods have among those as close; {@code null} when none is
     * within the mistakes allowed.
     *
     * @param candidates index words and how many foods have each
     */
    public static String correct(String word, Map<String, Integer> candidates) {
        int allowed = word.length() >= TWO_MISTAKES_FROM ? 2 : 1;
        String best = null;
        int bestDistance = Integer.MAX_VALUE;
        int bestCount = -1;
        for (Map.Entry<String, Integer> candidate : candidates.entrySet()) {
            String term = candidate.getKey();
            if (term.equals(word) || Math.abs(term.length() - word.length()) > allowed) {
                continue;
            }
            int distance = distance(word, term, allowed);
            int count = candidate.getValue();
            if (distance <= allowed && (distance < bestDistance || distance == bestDistance
                    && (count > bestCount || count == bestCount && term.compareTo(best) < 0))) {
                best = term;
                bestDistance = distance;
                bestCount = count;
            }
        }
        return best;
    }

    /**
     * The optimal string alignment distance (Levenshtein with swaps of neighbours), or {@code limit + 1} once it is
     * surely above the limit.
     */
    static int distance(String a, String b, int limit) {
        int n = a.length();
        int m = b.length();
        int[][] d = new int[n + 1][m + 1];
        for (int i = 0; i <= n; i++) {
            d[i][0] = i;
        }
        for (int j = 0; j <= m; j++) {
            d[0][j] = j;
        }
        for (int i = 1; i <= n; i++) {
            int rowMin = Integer.MAX_VALUE;
            for (int j = 1; j <= m; j++) {
                int cost = a.charAt(i - 1) == b.charAt(j - 1) ? 0 : 1;
                int value = Math.min(Math.min(d[i - 1][j] + 1, d[i][j - 1] + 1), d[i - 1][j - 1] + cost);
                if (i > 1 && j > 1 && a.charAt(i - 1) == b.charAt(j - 2) && a.charAt(i - 2) == b.charAt(j - 1)) {
                    value = Math.min(value, d[i - 2][j - 2] + 1);
                }
                d[i][j] = value;
                rowMin = Math.min(rowMin, value);
            }
            if (rowMin > limit) {
                return limit + 1;
            }
        }
        return d[n][m];
    }
}
