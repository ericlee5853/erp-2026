package com.example.ERPsystem;

import java.util.*;
import java.io.IOException;
import org.springframework.web.bind.annotation.*;
import org.springframework.http.ResponseEntity;
import com.example.ERPsystem.Access.User;

@RestController
class Exports {
    final EmployeeService people;
    final Access access;
    final OperationsService ops;
    final RequestService requests;
    final PermissionService permissions;
    final TaxInvoiceService invoices;

    Exports(EmployeeService people, Access access, OperationsService ops, RequestService requests,
            PermissionService permissions, TaxInvoiceService invoices) {
        this.people = people;
        this.access = access;
        this.ops = ops;
        this.requests = requests;
        this.permissions = permissions;
        this.invoices = invoices;
    }

    @GetMapping({ "/api/employee/excel", "/employees/excel", "/api/board/excel", "/board/excel",
            "/api/items/excel", "/items/excel", "/api/leave/excel", "/leave/excel", "/api/asset/excel",
            "/asset/excel", "/api/purchase/orders/excel", "/purchase/excel", "/api/finance/tax-invoices/excel",
            "/tax-invoice/excel", "/api/permissions/rules/excel", "/permissions/rules/excel" })
    ResponseEntity<byte[]> download(@RequestAttribute User user, @RequestParam Map<String, String> q,
            jakarta.servlet.http.HttpServletRequest req) throws IOException {
        String kind = req.getRequestURI().replaceFirst("^/api/", "/").split("/")[1];
        var rows = switch (kind) {
        case "employee", "employees" -> {
            var list = people.list(user, q);
            list.forEach(r -> access.salary(user, r));
            yield list;
        }
        case "items" -> ops.items(user, q);
        case "board" -> ops.notices(q);
        case "purchase" -> ops.orders(user, q);
        case "leave", "asset" ->
            requests.list(user, kind.equals("leave"), q.getOrDefault("box", "mine"), Data.str(q, "status"));
        case "permissions" -> permissions.rules(user);
        default -> invoices.list(user, q);
        };
        return Workbook.write(kind, rows);
    }

    @GetMapping({ "/api/permissions/employees/{n}/excel", "/permissions/employees/{n}/excel" })
    ResponseEntity<byte[]> grants(@RequestAttribute User user, @PathVariable long n) throws IOException {
        var info = permissions.grants(user, n);
        var rows = new ArrayList<Map<String, Object>>();
        ((Map<?, ?>) info.get("effectivePermissions"))
                .forEach((k, v) -> rows.add(Map.of("permissionCode", k, "scopeCode", v, "source", "effective")));
        for (var g : access.db.rows(
                "select g.*,p.permission_code from employee_permission_grant g join app_permission p using(permission_id) where employee_id=?",
                n))
            rows.add(g);
        return Workbook.write("permissions", rows);
    }
}
