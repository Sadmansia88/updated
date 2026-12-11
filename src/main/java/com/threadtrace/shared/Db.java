package com.threadtrace.shared;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;
import org.springframework.stereotype.Component;

import java.util.LinkedHashMap;
import java.util.Map;

/** Thin helper over JdbcClient: insert-with-generated-id and null-safe parameter maps. */
@Component
public class Db {
    private final JdbcClient jdbc;

    public Db(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    public JdbcClient jdbc() {
        return jdbc;
    }

    public long insert(String sql, Map<String, Object> params) {
        KeyHolder keys = new GeneratedKeyHolder();
        jdbc.sql(sql).params(params).update(keys, "id");
        Number key = keys.getKey();
        if (key == null) {
            throw new IllegalStateException("Insert returned no key: " + sql);
        }
        return key.longValue();
    }

    /** Parameter map that tolerates null values (Map.of does not). */
    public static Map<String, Object> p(Object... keyValues) {
        Map<String, Object> map = new LinkedHashMap<>();
        for (int i = 0; i < keyValues.length; i += 2) {
            map.put((String) keyValues[i], keyValues[i + 1]);
        }
        return map;
    }
}
