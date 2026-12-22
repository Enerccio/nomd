package com.github.enerccio.nomd.ui.workspace.sharing;

import com.github.enerccio.llm.commons.domain.service.SettingService;
import com.github.enerccio.llm.commons.loc.L;
import com.github.enerccio.llm.commons.loc.Localization;
import com.github.enerccio.llm.commons.ui.widgets.Notification;
import com.github.enerccio.llm.commons.utils.UIUtils;
import com.github.enerccio.nomd.domain.collections.Nutrient;
import com.github.enerccio.nomd.domain.model.MealGroup;
import com.github.enerccio.nomd.domain.model.impl.Food;
import com.github.enerccio.nomd.domain.model.impl.FoodShare;
import com.github.enerccio.nomd.domain.model.impl.settings.UserSetting;
import com.github.enerccio.nomd.domain.service.DiaryEntryService;
import com.github.enerccio.nomd.domain.service.FoodShareService;
import com.github.enerccio.nomd.loc.NM_L;
import com.github.enerccio.nomd.ui.NomdCssStyles;
import com.github.enerccio.nomd.ui.components.food.NutrientFormat;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.checkbox.Checkbox;
import com.vaadin.flow.component.combobox.ComboBox;
import com.vaadin.flow.component.datepicker.DatePicker;
import com.vaadin.flow.component.dialog.Dialog;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.Paragraph;
import com.vaadin.flow.component.html.Span;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Configurable;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * A food, a recipe or a meal offered to the user, looked at before it is accepted: its values, its foods and which of
 * them are the user's already. A food they have a copy of may be put onto it, or added as a new one; a meal goes into a
 * day and a meal of the diary.
 */
@Configurable(preConstruction = true)
public class OfferDialog extends Dialog {

    private static final List<Nutrient> SHOWN = List.of(Nutrient.ENERGY, Nutrient.PROTEIN, Nutrient.CARBS, Nutrient.FAT);

    @Autowired
    private Localization loc;

    @Autowired
    private FoodShareService shareService;

    @Autowired
    private SettingService settingService;

    private final FoodShare share;
    private final Runnable onAnswered;
    private final DatePicker day = new DatePicker();
    private final ComboBox<MealGroup> meal = new ComboBox<>();
    private final Checkbox planned = new Checkbox();

    /** @param onAnswered after it was accepted or declined */
    public OfferDialog(FoodShare share, Runnable onAnswered) throws Exception {
        this.share = share;
        this.onAnswered = onAnswered;
        FoodShareService.Look look = shareService.look(share);
        boolean isMeal = look.item() == null;
        setHeaderTitle(share.getName());
        addClassName(NomdCssStyles.DIARY_DIALOG);
        add(note(String.join(" · ", loc.getValue(share.getKind().getLabel()), String.format(loc.getLocale(),
                loc.getValue(NM_L.MSG_OFFER_FROM), FoodShareService.Person.of(share.getOwner()).name()))));
        if (share.getMessage() != null) {
            Paragraph message = new Paragraph(share.getMessage());
            message.addClassName(NomdCssStyles.SHARE_MESSAGE);
            add(message);
        }
        add(new Paragraph(values(look)));
        if (!look.parts().isEmpty()) {
            Div parts = new Div();
            parts.addClassName(NomdCssStyles.SHARE_LIST);
            look.parts().forEach(part -> parts.add(part(part)));
            add(parts);
        }
        if (look.item() != null && look.item().notes() != null && !look.item().notes().isBlank()) {
            Paragraph notes = new Paragraph(look.item().notes().strip());
            notes.addClassName(NomdCssStyles.SHARE_MESSAGE);
            add(notes);
        }
        if (look.target() != null) {
            add(new Paragraph(String.format(loc.getLocale(), loc.getValue(NM_L.MSG_OFFER_UPDATES), name(look.target()))));
        } else if (look.same() != null) {
            add(new Paragraph(String.format(loc.getLocale(), loc.getValue(NM_L.MSG_OFFER_SAME), name(look.same()))));
        }
        if (isMeal) {
            add(mealFields());
        }
        Button decline = new Button(loc.getValue(NM_L.LABEL_DECLINE), e -> decline());
        decline.addThemeVariants(ButtonVariant.LUMO_TERTIARY, ButtonVariant.LUMO_ERROR);
        decline.setDisableOnClick(true);
        getFooter().add(decline, new Button(loc.getValue(L.LABEL_CANCEL), e -> close()));
        if (look.target() != null) {
            getFooter().add(answer(NM_L.LABEL_ADD_AS_NEW, false), primary(answer(NM_L.LABEL_UPDATE_MINE, true)));
        } else {
            getFooter().add(primary(answer(isMeal ? NM_L.LABEL_ADD_TO_DIARY : NM_L.LABEL_ACCEPT_OFFER, false)));
        }
    }

    private Button answer(NM_L label, boolean update) {
        Button button = new Button(loc.getValue(label), e -> {
            accept(update);
            e.getSource().setEnabled(true);
        });
        button.setDisableOnClick(true);
        return button;
    }

    private static Button primary(Button button) {
        button.addThemeVariants(ButtonVariant.LUMO_PRIMARY);
        return button;
    }

    private static Span note(String text) {
        Span note = new Span(text);
        note.addClassName(NomdCssStyles.SHARE_NOTE);
        return note;
    }

    private String name(Food food) {
        return food.displayName(loc.getCurrentLanguage().code());
    }

    /** The energy and the macronutrients: per 100 g, per unit, or of all of a meal. */
    private String values(FoodShareService.Look look) {
        List<String> values = new ArrayList<>();
        for (Nutrient nutrient : SHOWN) {
            Double value = look.values().get(nutrient);
            if (value != null) {
                values.add(loc.getValue(nutrient.getLabel()) + " " + NutrientFormat.format(value,
                        nutrient.getUnit().getSymbol(), loc.getLocale()));
            }
        }
        String of = look.item() == null ? "" : look.item().perUnit()
                ? "1 " + (look.item().unitName() == null ? loc.getValue(NM_L.LABEL_UNIT) : look.item().unitName()) + ": "
                : "100 g: ";
        return values.isEmpty() ? "" : of + String.join(" · ", values);
    }

    private Div part(FoodShareService.Part part) {
        String unit = !part.item().perUnit() ? "g" : part.item().unitName() == null ? "×" : part.item().unitName();
        Span name = new Span(part.item().name() + " · " + NutrientFormat.format(part.line().base(), loc.getLocale()) + " " + unit);
        Span what = note(part.mine() == null ? loc.getValue(NM_L.MSG_OFFER_COPIED) : String.format(loc.getLocale(),
                loc.getValue(NM_L.MSG_OFFER_MINE), name(part.mine())));
        Div text = new Div(name, what);
        text.addClassName(NomdCssStyles.SHARE_TEXT);
        Div row = new Div(text);
        row.addClassName(NomdCssStyles.SHARE_ROW);
        return row;
    }

    private Div mealFields() throws Exception {
        UserSetting setting = settingService.getOrCreate(UserSetting.class);
        List<MealGroup> groups = new ArrayList<>(setting.getMealGroups());
        groups.add(new MealGroup(null, loc.getValue(NM_L.LABEL_OTHER)));
        day.setLabel(loc.getValue(NM_L.LABEL_SEARCH_DAY));
        day.setLocale(loc.getLocale());
        day.setValue(setting.dayOf(LocalDateTime.now()));
        day.setRequired(true);
        meal.setLabel(loc.getValue(NM_L.LABEL_MEAL));
        meal.setItems(groups);
        meal.setItemLabelGenerator(MealGroup::name);
        // the meal of the same name, when the user has one
        String same = MealGroup.resolve(setting.getMealGroups(), share.getName());
        meal.setValue(groups.stream().filter(g -> g.key() != null && g.key().equals(same)).findFirst().orElse(groups.getFirst()));
        planned.setLabel(loc.getValue(NM_L.LABEL_PLANNED));
        Div fields = new Div(day, meal, planned);
        fields.addClassName(NomdCssStyles.SHARE_MEAL);
        return fields;
    }

    private void accept(boolean update) {
        try {
            String done;
            if (share.getSourceUuid() == null) {
                if (day.getValue() == null) {
                    return;
                }
                shareService.acceptMeal(share, day.getValue(), meal.getValue() == null ? null : meal.getValue().key(),
                        planned.getValue());
                done = String.format(loc.getLocale(), loc.getValue(NM_L.MSG_OFFER_LOGGED), share.getName());
            } else {
                Food food = shareService.accept(share, update).food();
                done = String.format(loc.getLocale(), loc.getValue(update ? NM_L.MSG_OFFER_UPDATED : NM_L.MSG_OFFER_ADDED),
                        name(food));
            }
            close();
            Notification.success(done);
            onAnswered.run();
        } catch (DiaryEntryService.DayCompletedException e) {
            Notification.warning(loc.getValue(NM_L.MSG_DAY_COMPLETED));
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
        }
    }

    private void decline() {
        try {
            shareService.decline(share);
            close();
            onAnswered.run();
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
        }
    }

    /** For tests: accepts it. */
    public void acceptForTest(boolean update) {
        accept(update);
    }
}
