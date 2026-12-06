package com.example.ERPsystem;

import java.util.*;
import java.time.*;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.*;
import static com.example.ERPsystem.Data.*;
import com.example.ERPsystem.Access.User;

@Service
@Transactional(isolation = Isolation.READ_COMMITTED)
class RequestService {
    final Data db;
    final Access access;
    final Environment env;

    RequestService(Data db, Access access, Environment env) {
        this.db = db;
        this.access = access;
        this.env = env;
    }

    List<LocalDate> workingDays(LocalDate start, LocalDate end) {
        valid(!end.isBefore(start) && end.getYear() <= 9999 && start.getYear() >= 1000);
        Set<LocalDate> closed = new HashSet<>();
        for (int y = start.getYear(); y <= end.getYear(); y++) {
            String dates = env.getProperty("erp.calendar." + y,
                    env.matchesProfiles("preview & !mysql") ? "" : null);
            check(dates != null, 409, y + "년 회사 달력을 등록하세요.");
            for (String d : dates.split(","))
                if (!d.isBlank())
                    closed.add(LocalDate.parse(d.strip()));
        }
        return start.datesUntil(end.plusDays(1))
                .filter(d -> d.getDayOfWeek().getValue() <= 5 && !closed.contains(d)).toList();
    }

    List<Map<String, Object>> balances(long n) {
        var rows = db.rows(
                """
                        select a.*,coalesce(c.used_days,0) used_days,coalesce(c.pending_days,0) pending_days from leave_allowance a
                        left join (select allowance_id,sum(case when status='APPROVED' then charge_days else 0 end) used_days,
                        sum(case when status='PENDING' then charge_days else 0 end) pending_days
                        from leave_charge join leave_request using(leave_id) group by allowance_id) c using(allowance_id)
                        where a.employee_id=? order by period_start
                        """,
                n);
        for (var r : rows) {
            long left = num(r, "grantedDays") - num(r, "usedDays");
            r.put("remainingDays", left);
            r.put("availableDays", left - num(r, "pendingDays"));
        }
        return rows;
    }

    boolean covers(Map<String, Object> a, LocalDate d) {
        return !d.isBefore(LocalDate.parse(str(a, "periodStart")))
                && !d.isAfter(LocalDate.parse(str(a, "periodEnd")));
    }

    Object summary(User user) {
        var a = balances(user.number());
        Map<String, Object> s = new LinkedHashMap<>();
        for (String k : List.of("totalGrantedDays", "totalUsedDays", "remainingDays", "pendingDays",
                "availableDays"))
            s.put(k, 0);
        for (var r : a)
            if (covers(r, today())) {
                s.putAll(r);
                s.put("totalGrantedDays", r.get("grantedDays"));
                s.put("totalUsedDays", r.get("usedDays"));
            }
        s.put("allowances", a);
        s.put("leaveTypes", db.rows("select * from leave_type"));
        s.put("requests", list(user, true, "mine", ""));
        return s;
    }

    List<Map<String, Object>> list(User u, boolean leave, String box, String status) {
        boolean approval = "approval".equals(box);
        valid(approval || "mine".equals(box));
        String code = leave ? "LEAVE_APPROVE" : "ASSET_APPROVE";
        String select = leave ? "r.*,t.type_name leave_type_name,t.uses_allowance" : "r.*,t.item_name";
        String from = leave ? "leave_request r join leave_type t using(leave_type_id)"
                : "asset_request r join item t using(item_id)";
        String where = approval ? "(r.status='PENDING' or r.decided_by=?)" : "r.employee_id=?";
        var rows = db.rows("select " + select
                + ",e.employee_name,e.employee_number,e.department_id,e.team_id,d.employee_name decided_by_name from "
                + from
                + " join employee e on e.employee_id=r.employee_id left join employee d on d.employee_id=r.decided_by where "
                + where + " order by r.created_at desc", u.number());
        rows.removeIf(r -> (!status.isBlank() && !status.equals("ALL") && !status.equals(r.get("status")))
                || (approval && "PENDING".equals(r.get("status"))
                        && (u.number() == id(r, "employeeId") || !u.can(code, r))));
        if (approval)
            allow(u.has(code) || !rows.isEmpty());
        return rows;
    }

    Object detail(User user, String kind, long n) {
        boolean leave = kind.equals("leave");
        String key = leave ? "leaveId" : "assetRequestId";
        var owner = db.one(leave ? "select employee_id from leave_request where leave_id=?"
                : "select employee_id from asset_request where asset_request_id=?", n);
        String box = id(owner, "employeeId") == user.number() ? "mine" : "approval";
        return list(user, leave, box, "").stream().filter(row -> id(row, key) == n).findFirst()
                .orElseThrow(() -> new Problem(403, "조회 권한이 없습니다."));
    }

    Object leaveList(User user, Map<String, String> q) {
        var result = (Map<?, ?>) page(list(user, true, q.getOrDefault("box", "mine"), str(q, "status")), q);
        return Map.of("data", Map.of("items", result.get("content"), "page", result.get("page"), "totalElements",
                result.get("totalElements")));
    }

    Object leaves(User user) {
        return list(user, true, "approval", "");
    }

    Object assets(User user) {
        return list(user, false, "mine", "");
    }

    Object approvals(User user) {
        return list(user, false, "approval", "");
    }

    void applicant(User u, String code) {
        var e = db.one("select * from employee where employee_id=? for update", u.number());
        allow(flag(e, "isActive"));
        for (var other : db.rows("select * from employee where is_active=true and employee_id<>?", u.number()))
            if (access.resolve(other).can(code, e))
                return;
        throw new Problem(409, "본인 외에 결재할 수 있는 사원이 없습니다.");
    }

    Object leave(User user, Map<String, Object> b) {
        applicant(user, "LEAVE_APPROVE");
        long n = user.number(), type = id(b, "leaveTypeId");
        boolean charge = flag(db.one("select uses_allowance from leave_type where leave_type_id=?", type),
                "usesAllowance");
        LocalDate start = LocalDate.parse(str(b, "startDate")), end = LocalDate.parse(str(b, "endDate"));
        var days = workingDays(start, end);
        check(!days.isEmpty(), 400, "근무일이 없습니다.");
        check(db.rows(
                "select 1 from leave_request where employee_id=? and status in ('PENDING','APPROVED') and start_date<=? and end_date>=?",
                n, end, start).isEmpty(), 409, "휴가 기간이 중복됩니다.");
        long key = db.insert(
                "insert into leave_request(employee_id,leave_type_id,start_date,end_date,days,reason,status,created_at) values(?,?,?,?,?,?,'PENDING',?)",
                n, type, start, end, days.size(), required(b, "reason", 500), now());
        if (charge) {
            var periods = balances(n);
            Map<Long, Integer> counts = new HashMap<>();
            for (var d : days) {
                var matches = periods.stream().filter(a -> covers(a, d)).toList();
                check(matches.size() == 1, 409, "연차 부여기간 누락 또는 중복");
                var a = matches.get(0);
                int count = counts.merge(id(a, "allowanceId"), 1, Integer::sum);
                check(count <= num(a, "availableDays"), 409, "신청 가능한 연차가 부족합니다.");
            }
            counts.forEach((a, c) -> db.update("insert into leave_charge values(?,?,?)", key, a, c));
        }
        return Map.of("leaveId", key);
    }

    Object asset(User user, Map<String, Object> b) {
        applicant(user, "ASSET_APPROVE");
        return Map.of("assetRequestId", db.insert(
                "insert into asset_request(employee_id,item_id,quantity,reason,status,created_at) values(?,?,?,?,'PENDING',?)",
                user.number(), id(b, "itemId"), id(b, "quantity"), required(b, "reason", 500), now()));
    }

    Object decide(User user, String kind, long n, String action, Map<String, Object> b) {
        String decision = switch (action) {
        case "approve" -> "APPROVED";
        case "reject" -> "REJECTED";
        default -> b == null ? "" : str(b, "decision");
        };
        valid(Set.of("APPROVED", "REJECTED").contains(decision));
        boolean leave = kind.equals("leave");
        String table = leave ? "leave_request" : "asset_request", pk = leave ? "leave_id" : "asset_request_id";
        var r = db.one("select * from " + table + " where " + pk + "=? for update", n);
        long owner = id(r, "employeeId");
        var target = db.one("select * from employee where employee_id=? for update", owner);
        db.one("select employee_id from employee where employee_id=? for update", user.number());
        allow(owner != user.number()
                && access.active(user.number()).can(leave ? "LEAVE_APPROVE" : "ASSET_APPROVE", target));
        check("PENDING".equals(r.get("status")), 409, "이미 처리된 신청입니다.");
        if (!leave && decision.equals("APPROVED"))
            check(db.update("update item set stock_qty=stock_qty-? where item_id=? and stock_qty>=?",
                    r.get("quantity"), r.get("itemId"), r.get("quantity")) == 1, 409, "재고가 부족합니다.");
        String reason = decision.equals("REJECTED") && b != null ? str(b, "rejectReason") : null;
        valid(reason == null || reason.length() <= 500);
        db.update("update " + table + " set status=?,decided_by=?,decided_at=?,reject_reason=? where " + pk + "=?",
                decision, user.number(), now(), reason, n);
        var result = Map.of(leave ? "leaveId" : "assetRequestId", n, "status", decision);
        return action.equals("status") ? Map.of("data", result) : result;
    }
}
