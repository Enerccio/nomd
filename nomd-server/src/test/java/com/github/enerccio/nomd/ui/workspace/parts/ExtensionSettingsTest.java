package com.github.enerccio.nomd.ui.workspace.parts;

import com.github.enerccio.llm.commons.extensions.UserExtensionContainer;
import com.github.enerccio.llm.commons.test.PlatformUITestBase;
import com.github.enerccio.llm.commons.ui.widgets.UserExtensionAccordion;
import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.UI;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.tabs.TabSheet;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import static com.github.mvysny.kaributesting.v10.LocatorJ._find;
import static com.github.mvysny.kaributesting.v10.LocatorJ._get;
import static org.assertj.core.api.Assertions.assertThat;

/** The panels the extensions add for the user (the prompt history, ...) are in the settings' Extension Settings tab. */
class ExtensionSettingsTest extends PlatformUITestBase {

    @Autowired
    private UserExtensionContainer container;

    @Test
    void aPanelAnExtensionRegistersIsShownInTheSettings() throws Exception {
        login();
        UserExtensionContainer.Panel panel = new UserExtensionContainer.Panel("test.settings", loc -> "Prompt history",
                () -> new Span("Show prompt history"));
        container.register("test", panel);
        try {
            Component settings = new UserPart(null).create();
            UI.getCurrent().add(settings);
            // a TabSheet keeps only the content of the selected tab in the component tree
            TabSheet tabs = _get(TabSheet.class);
            // General, Language models, Nutrition labels, Diary, Nutrient targets, Extension Settings
            tabs.setSelectedIndex(5);
            assertThat(_find(UserExtensionAccordion.class)).hasSize(1);
            assertThat(_find(UserExtensionAccordion.class).getFirst().getChildren().count()).isEqualTo(1);
        } finally {
            container.unregisterAll("test");
        }
    }
}
