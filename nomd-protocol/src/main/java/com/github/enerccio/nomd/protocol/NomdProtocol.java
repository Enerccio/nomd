package com.github.enerccio.nomd.protocol;

/**
 * The public API of nomd. The source of truth is the JSON Schemas and the OpenAPI description on the classpath under
 * {@value #RESOURCE_ROOT}; the Java records that follow them live in this package.
 */
public final class NomdProtocol {

    /**
     * The folder of the protocol's resources on the classpath: {@code openapi.yaml} and {@code schemas/*.schema.json}.
     */
    public static final String RESOURCE_ROOT = "nomd-protocol";

    /**
     * The version of the API, {@code major.minor}, the same as {@code info.version} of {@code openapi.yaml}.
     */
    public static final String VERSION = "0.1";

    /** The path of the API on the server (the platform's {@code /api/v1}); the paths of {@code openapi.yaml} follow it. */
    public static final String API = "/api/v1";

    /** The scheme of the pairing link a phone's camera opens ({@code nomd://pair?server=...&offer=...}). */
    public static final String PAIR_SCHEME = "nomd";

    private NomdProtocol() {
    }
}
