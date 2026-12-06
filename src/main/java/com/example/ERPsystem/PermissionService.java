package com.example.ERPsystem;

import java.util.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import static com.example.ERPsystem.Data.*;
import com.example.ERPsystem.Access.User;

@Service
@Transactional
class PermissionService {
    final Data db;
    final Access access;

    PermissionService(Data db, Access access) {
        this.db = db;
        this.access = access;
    }

    List<Map<String, Object>> rules(User u) {
        allow(u.admin());
        return db.rows(
                "select a.*,r.role_name,d.department_name,g.grade_name,t.title_name from role_assignment_rule a join app_role r using(role_id) left join department d using(department_id) left join job_grade g using(grade_id) left join job_title t using(title_id) order by rule_id");
    }

    Object meta(User user) {
        allow(user.admin());
        return Map.of("rules", rules(user), "roles",
                db.rows("select * from app_role where role_code not in ('COMMON','HR_READER')"), "permissions",
                db.rows("select * from app_permission where permission_code not in ('SALARY_READ','PERMISSION_MANAGE')"));
    }

    Map<String, Object> grants(User user, long n) {
        allow(user.admin());
        return Map.of("effectivePermissions", access.resolve(access.person(n)).rights(), "manualGrants", db.rows(
                "select g.*,p.permission_code,e.employee_name granted_by_name from employee_permission_grant g join app_permission p using(permission_id) join employee e on e.employee_id=g.granted_by where g.employee_id=?",
                n));
    }

    void grant(User user, Map<String, Object> b) {
        allow(user.admin());
        long n = id(b, "employeeId"), p = id(b, "permissionId");
        var target = db.one("select * from employee where employee_id=? for update", n);
        String code = str(db.one("select permission_code from app_permission where permission_id=?", p),
                "permissionCode"), s = str(b, "scopeCode");
        valid(Access.scopes.contains(s));
        allow(!Set.of("SALARY_READ", "PERMISSION_MANAGE").contains(code));
        if (code.equals("SALARY_UPDATE"))
            allow(access.resolve(target).hr());
        if (Set.of("NOTICE_CREATE", "NOTICE_PIN", "EMPLOYEE_CREATE", "INVENTORY_READ", "PURCHASE_CREATE",
                "TAX_INVOICE_ISSUE").contains(code))
            valid(s.equals("ALL"));
        check(db.rows(
                "select 1 from employee_permission_grant where employee_id=? and permission_id=? and scope_code=? and revoked_at is null",
                n, p, s).isEmpty(), 409, "이미 부여된 권한입니다.");
        db.update(
                "insert into employee_permission_grant(employee_id,permission_id,scope_code,granted_by,granted_at) values(?,?,?,?,?)",
                n, p, s, user.number(), now());
        db.audit(user.number(), "GRANT_" + code, n);
    }

    void revoke(User user, long n) {
        allow(user.admin());
        check(db.update(
                "update employee_permission_grant set revoked_at=?,revoked_by=? where grant_id=? and revoked_at is null",
                now(), user.number(), n) == 1, 409, "유효한 부여 이력이 없습니다.");
        db.audit(user.number(), "REVOKE", n);
    }

    void add(User user, Map<String, Object> b) {
        save(user, null, b);
    }

    void edit(User user, long n, Map<String, Object> b) {
        save(user, n, b);
    }

    void save(User u, Long n, Map<String, Object> b) {
        allow(u.admin());
        long role = id(b, "roleId");
        Long d = optional(b, "departmentId"), g = optional(b, "gradeId"), t = optional(b, "titleId");
        valid(d != null || g != null || t != null);
        allow(!db.rows("select 1 from app_role where role_id=? and role_code not in ('COMMON','HR_READER')", role)
                .isEmpty());
        if (n == null)
            n = db.insert(
                    "insert into role_assignment_rule(role_id,department_id,grade_id,title_id) values(?,?,?,?)",
                    role, d, g, t);
        else
            check(db.update(
                    "update role_assignment_rule set role_id=?,department_id=?,grade_id=?,title_id=? where rule_id=?",
                    role, d, g, t, n) == 1, 404, "규칙 없음");
        db.audit(u.number(), "SAVE_RULE", n);
    }

    void delete(User user, long n) {
        allow(user.admin());
        check(db.update("delete from role_assignment_rule where rule_id=?", n) == 1, 404, "규칙 없음");
        db.audit(user.number(), "DELETE_RULE", n);
    }
}
