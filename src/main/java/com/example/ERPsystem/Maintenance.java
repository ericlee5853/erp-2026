package com.example.ERPsystem;

import java.time.LocalDate;
import org.springframework.boot.*;
import org.springframework.context.annotation.Profile;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import static com.example.ERPsystem.Data.*;

// Run as a one-shot process with database operator credentials. No HTTP entry point.
@Component
@Profile("mysql & maintenance")
class Maintenance implements ApplicationRunner {
    final Data db;
    final Environment env;

    Maintenance(Data db, Environment env) {
        this.db = db;
        this.env = env;
    }

    String value(String key) {
        String v = env.getRequiredProperty("ERP_" + key);
        valid(!v.isBlank());
        return v;
    }

    long number(String key) {
        long n = Long.parseLong(value(key));
        valid(n > 0);
        return n;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        String action = value("ACTION"), reason = value("REASON");
        valid(reason.length() <= 500);
        long actor, target;
        if (action.equals("bootstrap")) {
            check(db.rows("select 1 from system_admin for update").isEmpty()
                    && db.rows("select 1 from employee").isEmpty(), 409, "이미 초기화되었습니다.");
            String no = value("ADMIN_NUMBER");
            valid(no.matches("[0-9]{8}"));
            actor = db.insert(
                    "insert into employee(employee_number,password_hash,employee_name,department_id,grade_id,is_active) values(?,?,?,?,?,true)",
                    no, hash(value("ADMIN_PASSWORD")), value("ADMIN_NAME"), number("DEPARTMENT_ID"),
                    number("GRADE_ID"));
            db.update("insert into system_admin values(1,?)", actor);
            target = actor;
        } else {
            actor = number("ACTOR_ID");
            allow(id(db.one("select employee_id from system_admin where slot_id=1 for update"),
                    "employeeId") == actor);
            target = number("TARGET_ID");
            if (action.equals("item")) {
                db.one("select item_id from item where item_id=? for update", target);
                long price = Long.parseLong(value("PRICE")), level = Long.parseLong(value("REORDER_LEVEL"));
                valid(price >= 0 && level >= 0);
                db.update("update item set unit_price=?,reorder_level=? where item_id=?", price, level, target);
            } else {
                var e = db.one("select * from employee where employee_id=? for update", target);
                switch (action) {
                case "transfer" -> {
                    allow(flag(e, "isActive"));
                    db.update("update system_admin set employee_id=? where slot_id=1", target);
                }
                case "activate", "deactivate" -> {
                    allow(target != actor);
                    db.update("update employee set is_active=? where employee_id=?", action.equals("activate"),
                            target);
                }
                case "allowance" -> allowance(target);
                default -> throw new IllegalArgumentException("지원하지 않는 관리 작업");
                }
            }
        }
        db.update("insert into audit_event(actor_id,action_name,target_id,occurred_at,reason) values(?,?,?,?,?)",
                actor, action, target, now(), reason);
    }

    void allowance(long n) {
        LocalDate start = LocalDate.parse(value("START")), end = LocalDate.parse(value("END"));
        int days = Integer.parseInt(value("DAYS"));
        valid(!end.isBefore(start) && days >= 0 && days <= 65535);
        var matches = db.rows(
                "select * from leave_allowance where employee_id=? and period_start<=? and period_end>=? for update",
                n, end, start);
        if (matches.isEmpty()) {
            db.update(
                    "insert into leave_allowance(employee_id,period_start,period_end,granted_days) values(?,?,?,?)",
                    n, start, end, days);
            return;
        }
        var a = matches.get(0);
        check(matches.size() == 1 && start.toString().equals(a.get("periodStart"))
                && end.toString().equals(a.get("periodEnd")), 409, "부여기간 중복");
        long key = id(a, "allowanceId");
        var used = db.one(
                "select coalesce(sum(charge_days),0) used_days from leave_charge join leave_request using(leave_id) where allowance_id=? and status in ('APPROVED','PENDING')",
                key);
        check(days >= num(used, "usedDays"), 409, "승인·대기 일수보다 적습니다.");
        db.update("update leave_allowance set granted_days=? where allowance_id=?", days, key);
    }
}
