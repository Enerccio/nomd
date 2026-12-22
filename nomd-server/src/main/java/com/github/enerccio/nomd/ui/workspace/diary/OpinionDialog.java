package com.github.enerccio.nomd.ui.workspace.diary;

import com.github.enerccio.llm.commons.loc.L;
import com.github.enerccio.llm.commons.loc.Localization;
import com.github.enerccio.llm.commons.utils.UIUtils;
import com.github.enerccio.nomd.domain.model.impl.DiaryDay;
import com.github.enerccio.nomd.domain.service.DiaryDayService;
import com.github.enerccio.nomd.loc.NM_L;
import com.github.enerccio.nomd.ui.NomdCssStyles;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.dialog.Dialog;
import com.vaadin.flow.component.html.Paragraph;
import com.vaadin.flow.component.textfield.TextArea;
import com.vaadin.flow.data.value.ValueChangeMode;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Configurable;

import java.time.LocalDate;

/** What the user tells the evaluator about a day: kept on the day, and the day evaluated with it at once if they want. */
@Configurable(preConstruction = true)
public class OpinionDialog extends Dialog {

    @Autowired
    private Localization loc;

    @Autowired
    private DiaryDayService diaryDayService;

    private final LocalDate day;
    private final TextArea opinion = new TextArea();

    /**
     * @param saved    runs once it is kept
     * @param evaluate evaluates the day, {@code null} while an evaluation runs already
     */
    public OpinionDialog(LocalDate day, Runnable saved, Runnable evaluate) throws Exception {
        this.day = day;
        DiaryDay row = diaryDayService.findDay(day);
        setHeaderTitle(loc.getValue(NM_L.LABEL_MY_OPINION));
        addClassName(NomdCssStyles.DIARY_DIALOG);
        opinion.setAriaLabel(loc.getValue(NM_L.LABEL_MY_OPINION));
        opinion.setMaxLength(DiaryDayService.MAX_OPINION);
        opinion.setValueChangeMode(ValueChangeMode.LAZY);
        opinion.setMinRows(4);
        opinion.setWidthFull();
        opinion.setValue(row == null || row.getOpinion() == null ? "" : row.getOpinion());
        add(new Paragraph(loc.getValue(NM_L.MSG_OPINION_HINT)), opinion);
        Button save = new Button(loc.getValue(L.LABEL_SAVE), e -> {
            if (save()) {
                saved.run();
            }
        });
        Button both = new Button(loc.getValue(NM_L.LABEL_SAVE_AND_EVALUATE), e -> {
            if (save()) {
                saved.run();
                evaluate.run();
            }
        });
        both.addThemeVariants(ButtonVariant.LUMO_PRIMARY);
        both.setEnabled(evaluate != null);
        getFooter().add(new Button(loc.getValue(L.LABEL_CANCEL), e -> close()), save, both);
        opinion.focus();
    }

    private boolean save() {
        try {
            diaryDayService.setOpinion(day, opinion.getValue());
            close();
            return true;
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
            return false;
        }
    }

    /** For tests: writes the opinion and keeps it. */
    public void saveForTest(String text) {
        opinion.setValue(text);
        save();
    }
}
