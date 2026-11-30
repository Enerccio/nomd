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

    private NomdProtocol() {
    }
}
