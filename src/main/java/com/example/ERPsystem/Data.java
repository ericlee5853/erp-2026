package com.example.ERPsystem;

import java.util.*;
import java.sql.*;
import java.time.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.stereotype.Repository;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

@Repository
class Data {
    final JdbcTemplate sql;

    Data(JdbcTemplate sql) {
        this.sql = sql;
    }

    static final BCryptPasswordEncoder passwords = new BCryptPasswordEncoder();

    static LocalDate today() {
        return LocalDate.now(ZoneId.of("Asia/Seoul"));
    }

    static LocalDateTime now() {
        return LocalDateTime.now(ZoneId.of("Asia/Seoul"));
    }

    static class Problem extends RuntimeException {
        final int status;

        Problem(int status, String message) {
            super(message);
            this.status = status;
        }
    }

    static void check(boolean ok, int status, String msg) {
        if (!ok)
            throw new Problem(status, msg);
    }

    static void allow(boolean ok) {
        check(ok, 403, "권한이 없습니다.");
    }

    static void valid(boolean ok) {
        check(ok, 400, "입력값을 확인하세요.");
    }

    static String str(Map<String, ?> m, String k) {
        return Objects.toString(m.get(k), "").strip();
    }

    static String required(Map<String, ?> m, String k, int max) {
        String s = str(m, k);
        check(!s.isEmpty() && s.length() <= max, 400, k + " 입력을 확인하세요.");
        return s;
    }

    static long num(Map<String, ?> m, String k) {
        long n = Long.parseLong(str(m, k));
        valid(n >= 0 && n <= 999999999999999L);
        return n;
    }

    static long id(Map<String, ?> m, String k) {
        long n = num(m, k);
        valid(n > 0 && n <= 4294967295L);
        return n;
    }

    static Long optional(Map<String, ?> m, String k) {
        return str(m, k).isEmpty() || str(m, k).equals("0") ? null : id(m, k);
    }

    static boolean flag(Map<String, ?> m, String k) {
        String s = str(m, k);
        valid(Set.of("true", "false", "1", "0").contains(s));
        return s.equals("true") || s.equals("1");
    }

    static String hash(String password) {
        valid(password != null && !password.isBlank()
                && password.getBytes(java.nio.charset.StandardCharsets.UTF_8).length <= 72);
        return passwords.encode(password);
    }

    static String camel(String s) {
        StringBuilder b = new StringBuilder();
        boolean upper = false;
        for (char c : s.toLowerCase(Locale.ROOT).toCharArray()) {
            if (c == '_') {
                upper = true;
                continue;
            }
            b.append(upper ? Character.toUpperCase(c) : c);
            upper = false;
        }
        return b.toString();
    }

    List<Map<String, Object>> rows(String q, Object... args) {
        return sql.query(q, (rs, i) -> {
            Map<String, Object> row = new LinkedHashMap<>();
            var meta = rs.getMetaData();
            for (int j = 1; j <= meta.getColumnCount(); j++) {
                String k = camel(meta.getColumnLabel(j));
                Object v = rs.getObject(j);
                if (v instanceof Timestamp t)
                    v = t.toLocalDateTime().toString();
                if (v instanceof java.sql.Date d)
                    v = d.toString();
                if (Set.of("isActive", "isPinned", "usesAllowance").contains(k))
                    v = rs.getBoolean(j);
                row.put(k, v);
            }
            return row;
        }, args);
    }

    Map<String, Object> one(String q, Object... args) {
        var l = rows(q, args);
        check(!l.isEmpty(), 404, "자료를 찾을 수 없습니다.");
        return l.get(0);
    }

    int update(String q, Object... args) {
        return sql.update(q, args);
    }

    long insert(String q, Object... args) {
        var keys = new GeneratedKeyHolder();
        sql.update(c -> {
            var ps = c.prepareStatement(q, Statement.RETURN_GENERATED_KEYS);
            for (int i = 0; i < args.length; i++)
                ps.setObject(i + 1, args[i]);
            return ps;
        }, keys);
        return keys.getKey().longValue();
    }

    void audit(long actor, String action, long target) {
        update("insert into audit_event(actor_id,action_name,target_id,occurred_at) values(?,?,?,?)", actor,
                action, target, now());
    }

    static Object page(List<?> rows, Map<String, ?> q) {
        int p = str(q, "page").isEmpty() ? 0 : Math.toIntExact(num(q, "page"));
        int n = str(q, "size").isEmpty() ? 20 : Math.toIntExact(id(q, "size"));
        valid(n <= 200);
        return Map.of("content", rows.stream().skip((long) p * n).limit(n).toList(), "totalElements", rows.size(),
                "totalPages", (rows.size() + n - 1) / n, "page", p, "size", n);
    }
}
