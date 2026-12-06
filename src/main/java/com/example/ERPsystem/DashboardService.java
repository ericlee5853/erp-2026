package com.example.ERPsystem;

import java.util.*;
import java.math.BigDecimal;
import org.springframework.stereotype.Service;
import com.example.ERPsystem.Access.User;
import static com.example.ERPsystem.Data.*;

@Service
class DashboardService {
    final Data db;
    final RequestService requests;
    final EmployeeService people;
    final OperationsService ops;

    DashboardService(Data db, RequestService requests, EmployeeService people, OperationsService ops) {
        this.db = db;
        this.requests = requests;
        this.people = people;
        this.ops = ops;
    }

    Object dashboard(User user) {
        Map<String, Object> out = new LinkedHashMap<>();
        var summary = (Map<?, ?>) requests.summary(user);
        out.put("remainAnnual", summary.get("remainingDays"));
        out.put("totalAnnual", summary.get("totalGrantedDays"));
        var recent = new ArrayList<Map<String, String>>();
        for (boolean leave : List.of(true, false)) {
            var rows = requests.list(user, leave, "mine", "");
            Map<String, Integer> counts = new HashMap<>();
            for (var r : rows) {
                String status = str(r, "status");
                counts.merge(status.toLowerCase(Locale.ROOT), 1, Integer::sum);
                recent.add(Map.of("title",
                        leave ? "[휴가] " + str(r, "leaveTypeName") + " " + str(r, "startDate")
                                : "[비품] " + str(r, "itemName") + " " + str(r, "quantity") + "개",
                        "status", status, "createdAt", str(r, "createdAt")));
            }
            out.put(leave ? "myLeave" : "myAsset", counts);
            if (user.has(leave ? "LEAVE_APPROVE" : "ASSET_APPROVE"))
                out.put(leave ? "pendingLeaves" : "pendingAssets",
                        requests.list(user, leave, "approval", "PENDING").size());
        }
        recent.sort(Comparator.comparing((Map<String, String> r) -> r.get("createdAt")).reversed());
        out.put("myRecentRequests", recent.stream().limit(4).toList());
        var notices = ops.notices(Map.of());
        out.put("totalNoticeCount", notices.size());
        out.put("recentNotices", notices.stream().limit(4).toList());
        var departments = new TreeMap<String, Integer>();
        for (var e : people.list(user, Map.of()))
            if (flag(e, "isActive"))
                departments.merge(str(e, "departmentName"), 1, Integer::sum);
        out.put("deptCounts", departments);
        out.put("activeUserCount", departments.values().stream().mapToInt(Integer::intValue).sum());
        if (user.all("INVENTORY_READ"))
            out.put("items", ops.items(user, Map.of()));
        if (user.has("PURCHASE_READ"))
            out.put("pendingPurchaseCount", ops.orders(user, Map.of("status", "PENDING")).size());
        if (user.has("EXPENSE_READ")) {
            BigDecimal total = BigDecimal.ZERO;
            var start = today().withDayOfMonth(1);
            for (var r : db.rows(
                    "select e.employee_id,e.team_id,e.department_id,p.received_unit_price,p.ordered_qty from purchase_order p join employee e on e.employee_id=p.ordered_by where status='COMPLETED' and received_at>=? and received_at<?",
                    start, start.plusMonths(1)))
                if (user.can("EXPENSE_READ", r))
                    total = total.add(new BigDecimal(str(r, "receivedUnitPrice"))
                            .multiply(new BigDecimal(str(r, "orderedQty"))));
            out.put("monthlyPurchaseSpend", total);
        }
        if (user.has("TAX_INVOICE_READ")) {
            BigDecimal total = BigDecimal.ZERO;
            int count = 0;
            for (var r : db.rows(
                    "select e.employee_id,e.team_id,e.department_id,i.supply_amount,i.tax_amount from tax_invoice i join employee e on e.employee_id=i.requested_by where status='ISSUED'"))
                if (user.can("TAX_INVOICE_READ", r)) {
                    count++;
                    total = total.add(new BigDecimal(str(r, "supplyAmount")))
                            .add(new BigDecimal(str(r, "taxAmount")));
                }
            out.put("totalInvoiceAmount", total);
            out.put("totalInvoiceCount", count);
        }
        return out;
    }
}
