package com.github.enerccio.nomd;

import com.github.enerccio.llm.commons.DatabaseCheck;

import java.util.ArrayList;
import java.util.List;

/**
 * nomd's database: its Flyway history ({@code classpath:migration}, the platform's tables included) and the tables
 * every nomd database has, which the start, a restore and the backup before a migration check. Set on the
 * {@code configuration} bean ({@code databaseSchema}).
 */
public final class NomdDatabase {

    public static final DatabaseCheck.Schema SCHEMA = new DatabaseCheck.Schema("classpath:migration", coreTables());

    private NomdDatabase() {
    }

    private static List<String> coreTables() {
        List<String> tables = new ArrayList<>(DatabaseCheck.Schema.PLATFORM.coreTables());
        tables.add("foods");
        tables.add("diary_entries");
        return List.copyOf(tables);
    }
}
