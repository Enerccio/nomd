package com.github.enerccio.nomd.ui.workspace;

import java.util.List;
import java.util.Map;
import java.util.function.IntConsumer;
import java.util.function.IntSupplier;

/**
 * The tabs inside a part as places of the browser's history: the parameter {@code tab} with the id of the tab, none for
 * the first one.
 *
 * @param ids      the tabs' ids, in their order; they are in the users' addresses, so they stay the same
 * @param selected the index of the tab shown
 * @param select   shows the tab of the index
 */
public record PartTabs(List<String> ids, IntSupplier selected, IntConsumer select) {

    private static final String TAB = "tab";

    /** The address of the tab shown. */
    public Map<String, String> location() {
        int index = selected.getAsInt();
        return index <= 0 || index >= ids.size() ? Map.of() : Map.of(TAB, ids.get(index));
    }

    /** Shows the tab of the address, the first one when it names none. */
    public void show(Map<String, String> location) {
        int index = Math.max(0, ids.indexOf(location.getOrDefault(TAB, "")));
        if (index != selected.getAsInt()) {
            select.accept(index);
        }
    }
}
