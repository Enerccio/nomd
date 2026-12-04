package com.github.enerccio.nomd.ui.components.food;

/**
 * Draws EAN-13, UPC-A (as EAN-13 with a leading 0) and EAN-8 barcodes as SVG: the bars and the digits under them.
 * Other codes are not drawn.
 */
public final class Ean {

    private static final String[] L = {"0001101", "0011001", "0010011", "0111101", "0100011", "0110001", "0101111",
            "0111011", "0110111", "0001011"};
    private static final String[] PARITY = {"LLLLLL", "LLGLGG", "LLGGLG", "LLGGGL", "LGLLGG", "LGGLLG", "LGGGLL",
            "LGLGLG", "LGLGGL", "LGGLGL"};

    private static final int MODULE = 2;
    private static final int BAR_HEIGHT = 52;
    private static final int GUARD_HEIGHT = 58;
    private static final int QUIET = 9;

    private Ean() {
    }

    /** The modules (1 a bar, 0 a space) of the code, {@code null} when it is not an EAN-13, UPC-A or EAN-8. */
    static String modules(String code) {
        if (code == null || !code.matches("\\d+")) {
            return null;
        }
        if (code.length() == 12) {
            code = "0" + code;
        }
        StringBuilder bars = new StringBuilder("101");
        if (code.length() == 13) {
            String parity = PARITY[code.charAt(0) - '0'];
            for (int i = 1; i <= 6; i++) {
                int digit = code.charAt(i) - '0';
                bars.append(parity.charAt(i - 1) == 'L' ? L[digit] : g(digit));
            }
            bars.append("01010");
            for (int i = 7; i <= 12; i++) {
                bars.append(r(code.charAt(i) - '0'));
            }
        } else if (code.length() == 8) {
            for (int i = 0; i < 4; i++) {
                bars.append(L[code.charAt(i) - '0']);
            }
            bars.append("01010");
            for (int i = 4; i < 8; i++) {
                bars.append(r(code.charAt(i) - '0'));
            }
        } else {
            return null;
        }
        return bars.append("101").toString();
    }

    /** The SVG of the code, {@code null} when it cannot be drawn. */
    public static String svg(String code) {
        String modules = modules(code);
        if (modules == null) {
            return null;
        }
        boolean ean8 = code.length() == 8;
        int width = (modules.length() + 2 * QUIET) * MODULE;
        int height = GUARD_HEIGHT + 14;
        StringBuilder svg = new StringBuilder();
        svg.append("<svg xmlns='http://www.w3.org/2000/svg' class='barcode-svg' viewBox='0 0 ").append(width).append(' ')
                .append(height).append("' width='").append(width).append("' height='").append(height).append("'>");
        svg.append("<rect width='100%' height='100%' fill='#fff'/>");
        int half = ean8 ? 4 * 7 : 6 * 7;
        for (int i = 0; i < modules.length(); i++) {
            if (modules.charAt(i) != '1') {
                continue;
            }
            boolean guard = i < 3 || i >= modules.length() - 3 || (i >= 3 + half && i < 3 + half + 5);
            svg.append("<rect x='").append((QUIET + i) * MODULE).append("' y='2' width='").append(MODULE)
                    .append("' height='").append(guard ? GUARD_HEIGHT : BAR_HEIGHT).append("' fill='#000'/>");
        }
        String digits = code.length() == 12 ? "0" + code : code;
        svg.append("<text x='").append(width / 2).append("' y='").append(height - 2)
                .append("' text-anchor='middle' font-family='monospace' font-size='13' letter-spacing='2' fill='#000'>")
                .append(digits).append("</text>");
        return svg.append("</svg>").toString();
    }

    private static String r(int digit) {
        StringBuilder r = new StringBuilder();
        for (char c : L[digit].toCharArray()) {
            r.append(c == '0' ? '1' : '0');
        }
        return r.toString();
    }

    private static String g(int digit) {
        return new StringBuilder(r(digit)).reverse().toString();
    }
}
