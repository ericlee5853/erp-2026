package com.example.ERPsystem;

import java.util.*;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import com.example.ERPsystem.Access.User;
import static com.example.ERPsystem.Data.*;

// The existing Axios screens and standard form posts share the same transactional handlers.
@RestController
class Forms {
    final EmployeeService people;
    final PermissionService permissions;
    final OperationsService ops;
    final RequestService requests;
    final TaxInvoiceService invoices;
    final Data db;

    Forms(EmployeeService people, PermissionService permissions, OperationsService ops, RequestService requests,
            TaxInvoiceService invoices, Data db) {
        this.people = people;
        this.permissions = permissions;
        this.ops = ops;
        this.requests = requests;
        this.invoices = invoices;
        this.db = db;
    }

    ResponseEntity<Void> go(String path) {
        return ResponseEntity.status(303).header("Location", path).build();
    }

    @PostMapping("/login")
    ResponseEntity<Void> login(HttpServletRequest req, @RequestParam Map<String, Object> b) {
        people.login(b, req);
        return go("/");
    }

    @PostMapping("/logout")
    ResponseEntity<Void> logout(HttpServletRequest req) {
        people.logout(req.getSession());
        return go("/login");
    }

    @PostMapping({ "/mypage", "/employees/new", "/employees/{id}/edit", "/employees/{id}/salary",
            "/permissions/rules/new", "/permissions/rules/{id}/edit", "/permissions/rules/{id}/delete",
            "/permissions/employees/{id}/grants", "/permissions/employees/{id}/grants/{grant}/revoke",
            "/board/new", "/board/{id}/edit", "/board/{id}/delete", "/board/{id}/pin", "/leave/new", "/asset/new",
            "/leave/{id}/status", "/asset/{id}/status", "/purchase/new", "/purchase/{id}/complete",
            "/tax-invoice/issue", "/tax-invoice/{id}/refresh" })
    ResponseEntity<Void> submit(HttpServletRequest req, @RequestAttribute User user,
            @PathVariable Map<String, String> ids, @RequestParam Map<String, Object> b) {
        long n = ids.containsKey("id") ? id(ids, "id") : 0;
        String path = req.getRequestURI();
        b.remove("_csrf");
        if (path.equals("/mypage")) {
            people.profile(user, b);
            return go(path);
        }
        if (path.equals("/employees/new")) {
            people.create(user, b);
            return go("/employees");
        }
        if (path.startsWith("/employees/")) {
            if (path.endsWith("/salary"))
                people.salary(user, n, b);
            else
                people.edit(user, n, b);
            return go(user.can("EMPLOYEE_READ", db.one("select * from employee where employee_id=?", n))
                    ? "/employees/" + n
                    : "/");
        }
        if (path.startsWith("/permissions/rules/")) {
            if (n == 0)
                permissions.add(user, b);
            else if (path.endsWith("/edit"))
                permissions.edit(user, n, b);
            else
                permissions.delete(user, n);
            return go("/permissions/rules");
        }
        if (path.startsWith("/permissions/employees/")) {
            allow(user.admin());
            if (ids.containsKey("grant")) {
                long grant = id(ids, "grant");
                db.one("select grant_id from employee_permission_grant where grant_id=? and employee_id=?", grant,
                        n);
                permissions.revoke(user, grant);
            } else {
                b.put("employeeId", n);
                permissions.grant(user, b);
            }
            return go("/permissions/employees/" + n);
        }
        if (path.startsWith("/board/")) {
            if (n == 0)
                return go("/board/" + ((Map<?, ?>) ops.create(user, b)).get("noticeId"));
            ops.change(user, n, path.substring(path.lastIndexOf('/') + 1), b);
            return go(path.endsWith("/edit") ? "/board/" + n : "/board/list");
        }
        if (path.startsWith("/leave/") || path.startsWith("/asset/")) {
            String kind = path.split("/")[1];
            if (n != 0)
                requests.decide(user, kind, n, "status", b);
            else if (kind.equals("leave"))
                requests.leave(user, b);
            else
                requests.asset(user, b);
            return go("/" + kind + "/list?box=" + (n == 0 ? "mine" : "approval"));
        }
        if (path.startsWith("/purchase/")) {
            if (n == 0)
                ops.order(user, b);
            else
                ops.receive(user, n, b);
            return go(user.has("PURCHASE_READ") ? "/purchase/list" : "/");
        }
        if (n == 0) {
            var lines = new ArrayList<Map<String, Object>>();
            for (int i = 0; i < 99 && b.containsKey("items[" + i + "].name"); i++) {
                var row = new HashMap<String, Object>();
                for (String k : List.of("name", "quantity", "unitPrice", "supplyAmount", "taxAmount"))
                    row.put(k, b.get("items[" + i + "]." + k));
                lines.add(row);
            }
            if (!lines.isEmpty())
                b.put("items", lines);
            invoices.issue(user, b);
        } else
            invoices.refresh(user, n);
        return go(user.has("TAX_INVOICE_READ") ? "/tax-invoice/list" : "/");
    }
}
