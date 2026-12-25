package com.github.enerccio.nomd.domain.model;

import com.github.enerccio.nomd.domain.model.impl.Food;

import java.util.Locale;
import java.util.regex.Pattern;

/** The size of a food's package, from its portion that is named so. */
public final class PackageSizes {

    /** How a package is called in the languages of the food databases and the interface. */
    private static final Pattern PACKAGE = Pattern.compile("\\b(package|packet|pack|pckg|bag|box|can|jar|bottle|tin|carton"
            + "|balen[ií]|bal[ií]k|balí[čc]ek|plechovka|lahev|f[ľl]a[šs]a|sklenice|kelímek"
            + "|packung|p[äa]ckchen|dose|flasche|glas|becher|paquet|bo[iî]te|bouteille|pot"
            + "|paquete|envase|lata|botella|tarro|confezione|pacco|pacchetto|lattina|bottiglia|vasetto)\\b"
            + "|パック|袋|缶|瓶|箱|포장|봉지|캔|병|상자", Pattern.UNICODE_CHARACTER_CLASS);
    private static final String KEY = "package";

    private PackageSizes() {
    }

    /** Whether a portion of the name is a package. */
    public static boolean isPackage(String portion) {
        return portion != null && PACKAGE.matcher(portion.toLowerCase(Locale.ROOT)).find();
    }

    /** Grams of one package (units of a supplement), {@code null} when no portion says it. */
    public static Double of(Food food) {
        if (food == null) {
            return null;
        }
        for (Portion portion : food.getPortions()) {
            if (portion.name() == null) {
                continue;
            }
            boolean named = KEY.equals(portion.key()) || isPackage(portion.name());
            Double size = food.isPerUnit() ? portion.isOfUnits() ? portion.units() : null : portion.grams();
            if (named && size != null && size > 0) {
                return size;
            }
        }
        return null;
    }
}
