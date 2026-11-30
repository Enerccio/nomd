package com.github.enerccio.nomd.test;

import com.github.enerccio.llm.commons.test.PlatformTestBase;

/**
 * Base of nomd's tests that run against the real Spring wiring (services, JPA, Flyway on SQLite): the platform's
 * {@link PlatformTestBase} (users, logins, AIs on the mock model server) on nomd's context
 * ({@code test-application-config.xml}). Each test JVM has its own context and database: create data with unique names.
 */
public abstract class NomdTestBase extends PlatformTestBase {
}
