package com.github.enerccio.nomd.ui.workspace.diary;

import com.github.enerccio.llm.commons.loc.L;
import com.github.enerccio.llm.commons.loc.Localization;
import com.github.enerccio.llm.commons.ui.JavascriptLibrary;
import com.github.enerccio.llm.commons.ui.widgets.Notification;
import com.github.enerccio.nomd.domain.collections.Nutrient;
import com.github.enerccio.nomd.loc.NM_L;
import com.github.enerccio.nomd.ui.NomdCssStyles;
import com.vaadin.flow.component.UI;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.dialog.Dialog;
import com.vaadin.flow.component.html.Paragraph;
import com.vaadin.flow.component.icon.VaadinIcon;
import com.vaadin.flow.component.textfield.TextArea;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Configurable;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.FormatStyle;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * The selected rows of the diary (else the whole day) as text to paste into a chat with a language model: every food
 * fully expanded (a meal's foods, a recipe's ingredients, a stack's supplements under it), each with all the nutrients
 * it has for the amount eaten, then the total. Shown in a text area with a Copy button.
 */
@Configurable(preConstruction = true)
public class LlmExportDialog extends Dialog {

    @Autowired
    private Localization loc;

    private final String text;

    /**
     * @param rows  the rows to export: the selected ones (a row under another selected one is listed under it), or
     *              the day's top rows
     * @param basis what they are ("Whole day", "Breakfast", "3 items")
     */
    public LlmExportDialog(LocalDate day, List<DiaryTable.Row> rows, String basis) {
        text = text(day, rows, basis);
        setHeaderTitle(loc.getValue(NM_L.LABEL_EXPORT_FOR_LLM) + " · " + basis);
        addClassName(NomdCssStyles.LLM_EXPORT_DIALOG);
        TextArea area = new TextArea();
        area.setValue(text);
        area.setReadOnly(true);
        area.setWidthFull();
        area.addClassName(NomdCssStyles.LLM_EXPORT_TEXT);
        add(new Paragraph(loc.getValue(NM_L.MSG_LLM_EXPORT_HINT)), area);
        Button copy = new Button(loc.getValue(L.LABEL_COPY), VaadinIcon.COPY.create(), e -> {
            JavascriptLibrary.copyToClipboard(UI.getCurrent().getPage(), text, copied ->
                    Notification.show(loc.getValue(copied ? NM_L.MSG_COPIED_TO_CLIPBOARD : NM_L.MSG_LLM_EXPORT_NOT_COPIED)));
        });
        copy.addThemeVariants(ButtonVariant.LUMO_PRIMARY);
        getFooter().add(new Button(loc.getValue(L.LABEL_CLOSE), e -> close()), copy);
        setWidth("min(60em, 95vw)");
    }

    /** The text, for tests. */
    public String getText() {
        return text;
    }

    /** The rows as Markdown: a heading per row (deeper under its parent), its nutrients, then the total. */
    private String text(LocalDate day, List<DiaryTable.Row> rows, String basis) {
        StringBuilder out = new StringBuilder();
        out.append(String.format(loc.getLocale(), loc.getValue(NM_L.MSG_LLM_EXPORT_HEADER),
                day.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.FULL).withLocale(loc.getLocale())), basis))
                .append("\n\n");
        Set<DiaryTable.Row> chosen = new HashSet<>(rows);
        Map<Nutrient, Double> total = new EnumMap<>(Nutrient.class);
        for (DiaryTable.Row row : rows) {
            if (underChosen(row, chosen) || !eaten(row) || empty(row)) {
                continue;
            }
            row.getValues().forEach((nutrient, amount) -> total.merge(nutrient, amount, Double::sum));
            append(out, row, 2);
        }
        out.append("## ").append(loc.getValue(NM_L.LABEL_TOTAL)).append("\n\n");
        nutrients(out, total);
        return out.toString().strip() + "\n";
    }

    private void append(StringBuilder out, DiaryTable.Row row, int level) {
        out.append("#".repeat(Math.min(level, 6))).append(' ').append(row.getName());
        if (row.getAmountText() != null && !row.getAmountText().isBlank()) {
            out.append(" — ").append(row.getAmountText());
        }
        out.append("\n\n");
        nutrients(out, row.getValues());
        for (DiaryTable.Row child : row.getChildren()) {
            if (eaten(child) && !empty(child)) {
                append(out, child, level + 1);
            }
        }
    }

    /** Every nutrient with an amount, in the catalog's order: "- Protein: 12.5 g". */
    private void nutrients(StringBuilder out, Map<Nutrient, Double> values) {
        boolean any = false;
        for (Nutrient nutrient : Nutrient.values()) {
            Double amount = values.get(nutrient);
            if (amount != null) {
                out.append("- ").append(loc.getValue(nutrient.getLabel())).append(": ").append(number(amount))
                        .append(' ').append(nutrient.getUnit().getSymbol()).append('\n');
                any = true;
            }
        }
        if (!any) {
            out.append("- ").append(loc.getValue(NM_L.MSG_LLM_EXPORT_NO_VALUES)).append('\n');
        }
        out.append('\n');
    }

    /** Rows of food: not the measurements or the exercise. */
    private static boolean eaten(DiaryTable.Row row) {
        return switch (row.getKind()) {
            case BIOMETRICS, BIOMETRIC, EXERCISES, EXERCISE -> false;
            default -> true;
        };
    }

    /** A row with nothing in it: a meal or stack without food (a food without values is still listed). */
    private static boolean empty(DiaryTable.Row row) {
        return row.getValues().isEmpty() && row.getFood() == null
                && row.getChildren().stream().allMatch(child -> !eaten(child) || empty(child));
    }

    private static boolean underChosen(DiaryTable.Row row, Set<DiaryTable.Row> chosen) {
        for (DiaryTable.Row parent = row.getParent(); parent != null; parent = parent.getParent()) {
            if (chosen.contains(parent)) {
                return true;
            }
        }
        return false;
    }

    /** Three significant digits at most, no trailing zeros: 1234, 12.3, 0.123, 0.0012. */
    public static String number(double value) {
        if (value == 0) {
            return "0";
        }
        BigDecimal rounded = new BigDecimal(value).round(new java.math.MathContext(3, RoundingMode.HALF_UP));
        if (Math.abs(value) >= 1000) {
            rounded = new BigDecimal(value).setScale(0, RoundingMode.HALF_UP);
        }
        return rounded.stripTrailingZeros().toPlainString();
    }
}
