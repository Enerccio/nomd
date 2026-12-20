package com.github.enerccio.nomd.api;

import com.github.enerccio.llm.commons.api.ApiCall;
import com.github.enerccio.llm.commons.api.ApiDocs;
import com.github.enerccio.llm.commons.api.ApiResponse;
import com.github.enerccio.llm.commons.api.ApiRoute;
import com.github.enerccio.llm.commons.domain.security.model.ApiScope;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The calls of an area of nomd's API (the diary, the foods...), written as a list: {@code get("/days/{day}", "Diary",
 * "A day", call -> ...)}. Each becomes an {@link ApiRoute} that {@link NomdApi} registers with the platform's dispatcher,
 * which authenticates the key, runs the call as its user, checks the scope ({@code GET} needs {@link ApiScope#READ}, the
 * others {@link ApiScope#WRITE}) and maps the exceptions (400 for {@link IllegalArgumentException}, 409 for
 * {@link IllegalStateException}). A POST sent with a key ({@code ?turn=}) is answered once: its repeat gets the same
 * answer ({@link ApiTurns}).
 */
public final class Routes {

    /** Answers a call. */
    @FunctionalInterface
    public interface Handler {
        ApiResponse handle(ApiCall call) throws Exception;
    }

    private static final Pattern PARAMETER = Pattern.compile("\\{([a-zA-Z]+)}");

    /** The answers of the POSTs sent with a key ({@code ?turn=}), for their repeats after a lost connection. */
    static final ApiTurns TURNS = new ApiTurns();

    private final String tag;
    private final List<ApiRoute> routes = new ArrayList<>();

    /** The calls of the area of this name (the tag of the API's description). */
    public Routes(String tag) {
        this.tag = tag;
    }

    public List<ApiRoute> list() {
        return List.copyOf(routes);
    }

    public Routes get(String path, String summary, Handler handler) {
        return add("GET", path, summary, ApiDocs.Answer.OBJECT, handler);
    }

    public Routes getList(String path, String summary, Handler handler) {
        return add("GET", path, summary, ApiDocs.Answer.ARRAY, handler);
    }

    public Routes post(String path, String summary, Handler handler) {
        return add("POST", path, summary, ApiDocs.Answer.OBJECT, handler);
    }

    public Routes put(String path, String summary, Handler handler) {
        return add("PUT", path, summary, ApiDocs.Answer.OBJECT, handler);
    }

    public Routes delete(String path, String summary, Handler handler) {
        return add("DELETE", path, summary, ApiDocs.Answer.OBJECT, handler);
    }

    private Routes add(String method, String path, String summary, ApiDocs.Answer answer, Handler handler) {
        boolean reads = method.equals("GET");
        ApiDocs.Route route = new ApiDocs.Route(method, path, reads ? ApiScope.READ : ApiScope.WRITE, tag, summary, null, !reads,
                reads || method.equals("DELETE") ? ApiDocs.Body.NONE : ApiDocs.Body.COMMAND, answer);
        Map<String, String> parameters = new java.util.LinkedHashMap<>();
        Matcher matcher = PARAMETER.matcher(path);
        while (matcher.find()) {
            parameters.put(matcher.group(1), describe(matcher.group(1)));
        }
        Map<String, String> described = Map.copyOf(parameters);
        routes.add(new ApiRoute() {
            @Override
            public ApiDocs.Route route() {
                return route;
            }

            @Override
            public Map<String, String> pathParameters() {
                return described;
            }

            @Override
            public ApiResponse handle(ApiCall call) throws Exception {
                return method.equals("POST") ? TURNS.answer(call, handler) : handler.handle(call);
            }
        });
        return this;
    }

    private static String describe(String parameter) {
        return switch (parameter) {
            case "day" -> "A day, ISO (2026-12-04)";
            case "food" -> "A food: its id (uuid), or source:id of a food database";
            default -> "The " + parameter + "'s id (uuid)";
        };
    }
}
