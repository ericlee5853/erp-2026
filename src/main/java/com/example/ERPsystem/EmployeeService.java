package com.example.ERPsystem;

import java.util.*;
import jakarta.servlet.http.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import static com.example.ERPsystem.Data.*;
import com.example.ERPsystem.Access.User;

@Service
@Transactional
class EmployeeService {
    final Data db;
    final Access access;
    final Accounts accounts;

    EmployeeService(Data db, Access access, Accounts accounts) {
        this.accounts = accounts;
        this.db = db;
        this.access = access;
    }

    Object login(Map<String, Object> b, HttpServletRequest req) {
        var account = accounts.findByEmployeeNumberAndActiveTrue(str(b, "employeeNumber")).orElse(null);
        check(account != null && passwords.matches(Objects.toString(b.get("password"), ""), account.passwordHash),
                401, "사번 또는 비밀번호를 확인하세요.");
        req.changeSessionId();
        req.getSession().setAttribute("loginUser", account.id);
        req.getSession().removeAttribute("_csrf");
        return Map.of("success", true);
    }

    void logout(HttpSession session) {
        session.invalidate();
    }

    Object me(User user) {
        var e = access.person(user.number());
        e.put("permissions", user.rights());
        e.put("isSystemAdmin", user.admin());
        access.salary(user, e);
        return e;
    }

    Object profile(User user, Map<String, Object> b) {
        valid(b.containsKey("phone") || !str(b, "newPassword").isEmpty());
        long n = user.number();
        var e = db.one("select password_hash from employee where employee_id=? for update", n);
        if (b.containsKey("phone")) {
            valid(str(b, "phone").length() <= 20);
            db.update("update employee set phone=? where employee_id=?", str(b, "phone"), n);
        }
        if (!str(b, "newPassword").isEmpty()) {
            check(passwords.matches(Objects.toString(b.get("currentPassword"), ""), str(e, "passwordHash")), 400,
                    "현재 비밀번호를 확인하세요.");
            db.update("update employee set password_hash=? where employee_id=?",
                    hash(b.get("newPassword").toString()), n);
        }
        return me(user);
    }

    Object org() {
        return Map.of("departments", db.rows("select * from department"), "teams", db.rows("select * from team"),
                "grades", db.rows("select * from job_grade"), "titles", db.rows("select * from job_title"));
    }

    List<Map<String, Object>> list(User user, Map<String, String> q) {
        String term = q.getOrDefault("q", q.getOrDefault("keyword", "")).strip().toLowerCase(Locale.ROOT);
        var result = new ArrayList<Map<String, Object>>();
        for (var e : db.rows(Access.PEOPLE + "order by e.employee_number")) {
            boolean exact = str(e, "employeeNumber").equals(term);
            if (!user.can("EMPLOYEE_READ", e)) {
                allow(!exact);
                continue;
            }
            boolean match = switch (str(q, "type")) {
            case "dept" -> str(e, "departmentName").toLowerCase(Locale.ROOT).contains(term);
            case "team" -> str(e, "teamName").toLowerCase(Locale.ROOT).contains(term);
            case "empNo" -> str(e, "employeeNumber").contains(term);
            case "name" -> str(e, "employeeName").toLowerCase(Locale.ROOT).contains(term);
            default -> exact || str(e, "employeeName").toLowerCase(Locale.ROOT).contains(term)
                    || (q.containsKey("keyword")
                            && (str(e, "departmentName").toLowerCase(Locale.ROOT).contains(term)
                                    || str(e, "employeeNumber").contains(term)));
            };
            if (!match || List.of("teamId", "departmentId").stream()
                    .anyMatch(k -> !str(q, k).isEmpty() && !str(q, k).equals(str(e, k))))
                continue;
            if (!user.admin() && user.number() != id(e, "employeeId") && !user.hr())
                e.remove("phone");
            if (user.admin())
                e.put("isSystemAdmin",
                        !db.rows("select 1 from system_admin where employee_id=?", id(e, "employeeId")).isEmpty());
            result.add(e);
        }
        return result;
    }

    Object detail(User user, long n) {
        var e = access.person(n);
        allow(user.can("EMPLOYEE_READ", e));
        if (user.admin())
            e.put("isSystemAdmin", access.resolve(e).admin());
        if (!user.admin() && !user.hr() && user.number() != n)
            e.remove("phone");
        access.salary(user, e);
        return e;
    }

    Object create(User user, Map<String, Object> b) {
        allow(user.all("EMPLOYEE_CREATE"));
        String no = required(b, "employeeNumber", 8);
        valid(no.matches("[0-9]{8}"));
        valid(str(b, "phone").length() <= 20);
        long n = db.insert(
                "insert into employee(employee_number,password_hash,employee_name,department_id,team_id,grade_id,title_id,phone,is_active) values(?,?,?,?,?,?,?,?,true)",
                no, hash(Objects.toString(b.get("password"), "")), required(b, "employeeName", 80),
                id(b, "departmentId"), optional(b, "teamId"), id(b, "gradeId"), optional(b, "titleId"),
                str(b, "phone"));
        validateMove(user, null, access.person(n));
        if (optionalSalary(b))
            salary(user, n, b);
        db.audit(user.number(), "CREATE_EMPLOYEE", n);
        return Map.of("employeeId", n);
    }

    boolean optionalSalary(Map<String, Object> b) {
        return !str(b, "annualSalary").isEmpty();
    }

    void validateMove(User actor, User old, Map<String, Object> e) {
        User next = access.resolve(e);
        if (next.team() != null)
            check(!db
                    .rows("select 1 from team where department_id=? and team_id=?", next.department(), next.team())
                    .isEmpty(), 400, "부서와 팀이 일치하지 않습니다.");
        if (actor.admin())
            return;
        for (String c : List.of("SALARY_READ", "SALARY_UPDATE", "LEAVE_APPROVE", "ASSET_APPROVE",
                "EMPLOYEE_CREATE", "EMPLOYEE_UPDATE", "PERMISSION_MANAGE")) {
            if (!next.has(c))
                continue;
            allow(old != null
                    && Access.scopes.indexOf(old.rights().get(c)) >= Access.scopes.indexOf(next.rights().get(c)));
            if ("TEAM".equals(next.rights().get(c)))
                allow(Objects.equals(old.team(), next.team()));
            if ("DEPARTMENT".equals(next.rights().get(c)))
                allow(old.department() == next.department());
        }
    }

    Object edit(User user, long n, Map<String, Object> b) {

        var e = db.one("select * from employee where employee_id=? for update", n);
        User old = access.resolve(e);
        allow(user.can("EMPLOYEE_UPDATE", e) && (user.admin() || (!old.admin() && n != user.number())));
        for (String k : List.of("departmentId", "teamId", "gradeId", "titleId"))
            if (b.containsKey(k))
                e.put(k, b.get(k));
        boolean active = b.containsKey("isActive") ? flag(b, "isActive") : flag(e, "isActive");
        if (active != flag(e, "isActive"))
            allow(user.admin() && !old.admin());
        validateMove(user, old, e);
        if (old.hr() && !Objects.equals(optional(e, "teamId"), access.hrTeam))
            db.update(
                    "update employee_permission_grant set revoked_by=?,revoked_at=? where employee_id=? and revoked_at is null and permission_id in (select permission_id from app_permission where permission_code='SALARY_UPDATE')",
                    user.number(), now(), n);
        db.update(
                "update employee set department_id=?,team_id=?,grade_id=?,title_id=?,is_active=? where employee_id=?",
                id(e, "departmentId"), optional(e, "teamId"), id(e, "gradeId"), optional(e, "titleId"), active, n);
        if (optionalSalary(b)) {
            allow(user.can("SALARY_UPDATE", e));
            salary(access.active(user.number()), n, b);
        }
        db.audit(user.number(), "EDIT_EMPLOYEE", n);
        return Map.of("employeeId", n);
    }

    Object salary(User user, long n, Map<String, Object> b) {
        var e = db.one("select * from employee where employee_id=? for update", n);
        allow(user.can("SALARY_UPDATE", e));
        long amount = num(b, "annualSalary");
        if (db.rows("select 1 from employee_salary where employee_id=?", n).isEmpty())
            db.update("insert into employee_salary values(?,?)", n, amount);
        else
            db.update("update employee_salary set annual_salary=? where employee_id=?", amount, n);
        db.audit(user.number(), "SALARY_UPDATE", n);
        return Map.of("employeeId", n);
    }
}
