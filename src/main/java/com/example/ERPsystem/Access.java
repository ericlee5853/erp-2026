package com.example.ERPsystem;

import java.util.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import static com.example.ERPsystem.Data.*;

@Service
class Access {
    final Data db;
    final long hrTeam;

    Access(Data db, @Value("${erp.hr-team:${HR_TEAM_ID:0}}") long hrTeam) {
        this.db = db;
        this.hrTeam = hrTeam;
    }

    static final String PEOPLE = "select e.employee_id,e.employee_number,e.employee_name,e.phone,e.is_active,e.department_id,e.team_id,e.grade_id,e.title_id,d.department_name,t.team_name,g.grade_name,j.title_name from employee e join department d using(department_id) left join team t on t.team_id=e.team_id join job_grade g on g.grade_id=e.grade_id left join job_title j on j.title_id=e.title_id ";
    static final List<String> scopes = List.of("SELF", "TEAM", "DEPARTMENT", "ALL");

    record User(long number, Long team, long department, boolean admin, boolean hr, Map<String, String> rights) {
        boolean has(String code) {
            return admin || rights.containsKey(code);
        }

        boolean all(String code) {
            return admin || "ALL".equals(rights.get(code));
        }

        boolean can(String code, Map<String, ?> target) {
            if (admin)
                return true;
            return switch (rights.getOrDefault(code, "")) {
            case "ALL" -> true;
            case "DEPARTMENT" -> department == id(target, "departmentId");
            case "TEAM" -> team != null && team.equals(optional(target, "teamId"));
            case "SELF" -> number == id(target, "employeeId");
            default -> false;
            };
        }
    }

    Map<String, Object> person(long n) {
        return db.one(PEOPLE + "where e.employee_id=?", n);
    }

    User active(long n) {
        var l = db.rows("select * from employee where employee_id=? and is_active=true", n);
        check(!l.isEmpty(), 401, "로그인이 필요합니다.");
        return resolve(l.get(0));
    }

    User resolve(Map<String, ?> e) {
        long n = id(e, "employeeId"), dept = id(e, "departmentId");
        Long team = optional(e, "teamId");
        boolean hr = Objects.equals(team, hrTeam),
                admin = !db.rows("select 1 from system_admin where slot_id=1 and employee_id=?", n).isEmpty();
        Map<String, String> rights = new TreeMap<>();
        if (admin) {
            for (var p : db.rows("select permission_code from app_permission"))
                rights.put(str(p, "permissionCode"), "ALL");
        } else {
            var grants = db.rows(
                    """
                            select p.permission_code,rp.scope_code from role_permission rp join app_permission p using(permission_id)
                            join app_role r on r.role_id=rp.role_id
                            where r.role_code='COMMON' or (r.role_code='HR_READER' and ?=1)
                            or (r.role_code not in ('COMMON','HR_READER') and exists
                            (select 1 from role_assignment_rule a where a.role_id=r.role_id and (a.department_id is null or a.department_id=?)
                            and (a.grade_id is null or a.grade_id=?) and (a.title_id is null or a.title_id=?)))
                            union all select p.permission_code,g.scope_code from employee_permission_grant g join app_permission p using(permission_id)
                            where g.employee_id=? and g.revoked_at is null
                            """,
                    hr ? 1 : 0, dept, id(e, "gradeId"), optional(e, "titleId"), n);
            for (var g : grants) {
                String c = str(g, "permissionCode"), s = str(g, "scopeCode");
                if (c.equals("PERMISSION_MANAGE") || (!hr && c.startsWith("SALARY_")))
                    continue;
                if (s.equals("TEAM") && team == null)
                    continue;
                rights.merge(c, s, (a, b) -> scopes.indexOf(a) > scopes.indexOf(b) ? a : b);
            }
        }
        return new User(n, team, dept, admin, hr, rights);
    }

    void salary(User u, Map<String, Object> row) {
        if (u.can("SALARY_READ", row))
            row.put("annualSalary",
                    db.rows("select annual_salary from employee_salary where employee_id=?", id(row, "employeeId"))
                            .stream().map(r -> r.get("annualSalary")).findFirst().orElse(null));
    }
}
