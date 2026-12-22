package com.github.enerccio.nomd.ui.workspace;

import com.github.enerccio.llm.commons.domain.service.OsgiService;
import com.github.enerccio.llm.commons.test.PlatformUITestBase;
import com.github.enerccio.nomd.domain.model.impl.Food;
import com.github.enerccio.nomd.domain.service.FoodEditService;
import com.github.enerccio.nomd.ui.workspace.phone.PhoneWorkspace;
import com.github.mvysny.kaributesting.v10.LocatorJ;
import com.vaadin.flow.component.UI;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.dialog.Dialog;
import com.vaadin.flow.component.textfield.TextField;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.config.ConfigurableListableBeanFactory;
import org.springframework.beans.factory.support.DefaultSingletonBeanRegistry;
import org.springframework.beans.factory.annotation.Autowired;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/** The places of the workspace in the address: each is shown again from its parameters, and unsaved work is kept. */
class WorkspaceNavigationTest extends PlatformUITestBase {

    @Autowired
    private FoodEditService foodEditService;

    @Autowired
    private ConfigurableListableBeanFactory beans;

    /** The administration lists the extensions; the tests run without any. */
    @BeforeEach
    void noExtensions() {
        beans.registerSingleton("noExtensions", Proxy.newProxyInstance(getClass().getClassLoader(),
                new Class<?>[]{OsgiService.class}, (_, method, _) -> method.getReturnType() == List.class ? List.of()
                        : method.getReturnType() == boolean.class ? (Object) false : null));
    }

    @AfterEach
    void removeExtensions() {
        ((DefaultSingletonBeanRegistry) beans).destroySingleton("noExtensions");
    }

    private <T extends Workspace> T open(T workspace) throws Exception {
        UI.getCurrent().add(workspace.create());
        workspace.refresh();
        return workspace;
    }

    private DesktopWorkspace desktop() throws Exception {
        login();
        return open(new DesktopWorkspace());
    }

    private PhoneWorkspace phone() throws Exception {
        login();
        return open(new PhoneWorkspace());
    }

    private Food food(String name) throws Exception {
        Food food = new Food();
        food.setName(name);
        return foodEditService.save(food, null).food();
    }

    private static void roundTrip(Workspace workspace, Map<String, String> place) {
        workspace.show(place);
        assertThat(workspace.location()).isEqualTo(place);
    }

    @Test
    void everyPlaceOfTheDesktopIsShownFromItsAddress() throws Exception {
        DesktopWorkspace workspace = desktop();
        String oats = food("Oats").getUuid();
        assertThat(workspace.location()).isEmpty();
        for (Map<String, String> place : List.of(
                Map.of("view", "diary"),
                Map.of("view", "diary", "day", "2026-01-02"),
                Map.of("view", "recipes"),
                Map.of("view", "custom-foods", "food", oats),
                Map.of("view", "custom-foods"),
                Map.of("view", "recipes", "custom-foods", oats),
                Map.of("view", "food-database", "recipes", "list"),
                Map.of("view", "supplements"),
                Map.of("view", "statistics", "tab", "reviews"),
                Map.of("view", "statistics"),
                Map.of("view", "settings", "tab", "targets"),
                Map.of("view", "settings"),
                Map.of("view", "trash"),
                Map.<String, String>of())) {
            roundTrip(workspace, place);
        }
    }

    @Test
    void anAddressThatNamesNothingShowsTheNearestPlace() throws Exception {
        DesktopWorkspace workspace = desktop();
        workspace.show(Map.of("view", "nowhere"));
        assertThat(workspace.location()).isEmpty();
        workspace.show(Map.of("view", "diary", "day", "2026-13-45"));
        assertThat(workspace.location()).containsExactly(Map.entry("view", "diary"));
        workspace.show(Map.of("view", "custom-foods", "food", "no-such-food"));
        assertThat(workspace.location()).containsExactly(Map.entry("view", "custom-foods"));
        // a custom food is not in the recipes
        workspace.show(Map.of("view", "recipes", "food", food("Rice").getUuid()));
        assertThat(workspace.location()).containsExactly(Map.entry("view", "recipes"));
    }

    @Test
    void onlyAnAdministratorSeesTheAdministration() throws Exception {
        Map<String, String> jobs = Map.of("view", "admin", "tab", "jobs");
        DesktopWorkspace users = desktop();
        users.show(jobs);
        assertThat(users.location()).isEmpty();

        loginAdmin();
        DesktopWorkspace administrators = open(new DesktopWorkspace());
        roundTrip(administrators, jobs);
        roundTrip(administrators, Map.of("view", "admin"));
        roundTrip(administrators, Map.of("view", "diary"));
    }

    @Test
    void aFoodWithUnsavedChangesAsksBeforeItsListIsShown() throws Exception {
        DesktopWorkspace workspace = desktop();
        String oats = food("Oats").getUuid();
        Map<String, String> place = Map.of("view", "custom-foods", "food", oats);
        workspace.show(place);
        List<String> left = new ArrayList<>();
        workspace.leave(Map.of("view", "custom-foods"), () -> left.add("saved"));
        assertThat(left).containsExactly("saved");

        LocatorJ._get(TextField.class, spec -> spec.withValue("Oats")).setValue("Rolled oats");
        workspace.leave(Map.of("view", "custom-foods"), () -> left.add("list"));
        assertThat(left).as("asked first").hasSize(1);
        assertThat(LocatorJ._get(Dialog.class).isOpened()).isTrue();
        LocatorJ._click(LocatorJ._get(Button.class, spec -> spec.withText("Discard Changes")));
        assertThat(left).containsExactly("saved", "list");
        // another part leaves the food as it is, as its tab does
        workspace.leave(Map.of("view", "diary"), () -> left.add("diary"));
        assertThat(left).last().isEqualTo("diary");
    }

    @Test
    void unsavedSettingsKeepThePage() throws Exception {
        for (Workspace workspace : List.of(desktop(), phone())) {
            workspace.show(Map.of("view", "settings"));
            workspace.setNavigationLocked(true);
            List<String> left = new ArrayList<>();
            workspace.leave(Map.of(), () -> left.add("start"));
            assertThat(left).isEmpty();
            workspace.leave(Map.of("view", "settings", "tab", "diary"), () -> left.add("tab"));
            assertThat(left).containsExactly("tab");
        }
    }

    @Test
    void thePhoneStartsWithTheDiary() throws Exception {
        PhoneWorkspace workspace = phone();
        assertThat(workspace.location()).isEmpty();
        roundTrip(workspace, Map.of("view", "diary", "day", "2026-01-02"));
        roundTrip(workspace, Map.of("view", "settings", "tab", "diary"));
        roundTrip(workspace, Map.of("view", "models"));
        // a part only the desktop has
        workspace.show(Map.of("view", "recipes"));
        assertThat(workspace.location()).isEmpty();
    }
}
