package com.github.enerccio.nomd.api;

import com.github.enerccio.llm.commons.api.ApiDispatcher;
import com.github.enerccio.llm.commons.api.ApiRoute;
import org.springframework.beans.factory.InitializingBean;
import org.springframework.beans.factory.annotation.Autowired;

import java.util.List;

/**
 * nomd's HTTP API ({@code /api/v1}, the phone apps' API; the wire format is {@code nomd-protocol}): registers the calls of
 * each {@link Area} with the platform's dispatcher when the application starts.
 */
public class NomdApi implements InitializingBean {

    /** An area of the API: a bean that gives its calls. */
    public interface Area {
        List<ApiRoute> routes();
    }

    @Autowired
    private ApiDispatcher dispatcher;

    @Autowired
    private List<Area> areas;

    @Override
    public void afterPropertiesSet() {
        for (Area area : areas) {
            for (ApiRoute route : area.routes()) {
                dispatcher.registerRoute(route);
            }
        }
    }
}
