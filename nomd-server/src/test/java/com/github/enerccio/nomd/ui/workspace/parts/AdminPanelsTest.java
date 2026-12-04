package com.github.enerccio.nomd.ui.workspace.parts;

import com.github.enerccio.llm.commons.test.PlatformUITestBase;
import com.github.enerccio.llm.commons.ui.components.ApiAccessView;
import com.github.enerccio.llm.commons.ui.components.ApiKeysView;
import com.github.enerccio.llm.commons.ui.widgets.ThemeSwitch;
import com.github.enerccio.llm.commons.ui.workspace.parts.admin.GpuPanel;
import com.github.enerccio.llm.commons.ui.workspace.parts.admin.JobsPanel;
import com.github.enerccio.llm.commons.ui.workspace.parts.admin.ResourceGarbagePanel;
import com.github.enerccio.llm.commons.ui.workspace.parts.admin.UpdatePanel;
import com.vaadin.flow.component.UI;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The panels the Admin page takes from the platform (resource files, jobs, GPUs, update, API access), the API keys of
 * the settings and the theme switch find their services in nomd's Spring context. (The Admin page itself needs OSGi
 * for its Extensions tab, which the tests run without.)
 */
class AdminPanelsTest extends PlatformUITestBase {

    @Test
    void thePanelsOfThePlatformAreBuilt() throws Exception {
        loginAdmin();
        ResourceGarbagePanel resources = new ResourceGarbagePanel();
        assertThat(resources.create()).isNotNull();
        resources.refresh();
        assertThat(new JobsPanel().create()).isNotNull();
        GpuPanel gpus = new GpuPanel();
        assertThat(gpus.create()).isNotNull();
        gpus.refresh();
        UpdatePanel update = new UpdatePanel();
        assertThat(update.create()).isNotNull();
        update.refresh();
        UI.getCurrent().add(new ApiAccessView(), new ApiKeysView(), new ThemeSwitch());
    }
}
