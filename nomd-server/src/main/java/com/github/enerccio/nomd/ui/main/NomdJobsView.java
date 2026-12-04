package com.github.enerccio.nomd.ui.main;

import com.github.enerccio.llm.commons.ui.main.JobsView;
import com.github.enerccio.llm.commons.utils.BuildInfo;
import com.github.enerccio.nomd.loc.NM_L;
import com.vaadin.flow.router.Route;
import org.springframework.beans.factory.annotation.Configurable;

/** {@code /jobs}: the platform's {@link JobsView} (the jobs that run now) with nomd's login. */
@Route("jobs")
@Configurable(preConstruction = true)
public class NomdJobsView extends JobsView {

    @Override
    protected String getAppTitle() {
        return "nomd";
    }

    @Override
    protected String getAppDescription() {
        return loc.getValue(NM_L.LABEL_APP_DESC);
    }

    @Override
    protected String getAppAdditionalInformation() {
        return BuildInfo.current().getNamedShortText();
    }
}
