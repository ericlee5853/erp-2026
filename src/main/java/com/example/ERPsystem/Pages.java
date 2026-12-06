package com.example.ERPsystem;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.*;

import com.example.ERPsystem.Access.User;

@Controller
class Pages {
    final Access access;

    Pages(Access access) {
        this.access = access;
    }

    @ModelAttribute("_csrf")
    Object token(HttpServletRequest req) {
        return req.getAttribute("_csrf");
    }

    @GetMapping({ "/", "/403", "/mypage", "/employees", "/employees/new", "/employees/{id:[0-9]+}",
            "/employees/{id}/edit", "/permissions/rules", "/permissions/employees/{id}", "/board/list",
            "/board/new", "/board/{id:[0-9]+}", "/board/{id}/edit", "/leave/list", "/leave/new",
            "/leave/{id:[0-9]+}", "/asset/list", "/asset/new", "/asset/{id:[0-9]+}", "/items", "/purchase/list",
            "/purchase/new", "/purchase/{id:[0-9]+}", "/tax-invoice/list", "/tax-invoice/issue",
            "/tax-invoice/{id:[0-9]+}" })
    String view(HttpServletRequest req, @RequestAttribute User user,
            jakarta.servlet.http.HttpServletResponse res) {
        String path = req.getRequestURI();
        String right = switch (path) {
        case "/employees/new" -> "EMPLOYEE_CREATE";
        case "/board/new" -> "NOTICE_CREATE";
        case "/items" -> "INVENTORY_READ";
        case "/purchase/new" -> "PURCHASE_CREATE";
        case "/purchase/list" -> "PURCHASE_READ";
        case "/tax-invoice/list" -> "TAX_INVOICE_READ";
        case "/tax-invoice/issue" -> "TAX_INVOICE_ISSUE";
        default -> "";
        };
        if (path.matches("/employees/[0-9]+(/edit)?")) {
            var target = access.person(Long.parseLong(path.split("/")[2]));
            if (!user.can(path.endsWith("/edit") ? "EMPLOYEE_UPDATE" : "EMPLOYEE_READ", target)) {
                res.setStatus(403);
                return "error/403";
            }
        }
        if (path.equals("/403") || (path.startsWith("/permissions/") && !user.admin())
                || (!right.isEmpty() && !user.has(right))) {
            res.setStatus(403);
            return "error/403";
        }
        return switch (path) {
        case "/" -> "dashboard/index";
        case "/mypage" -> "employee/mypage";
        case "/items" -> "inventory/list";
        case "/employees" -> "employee/list";
        case "/permissions/rules" -> "permission/rules";
        case "/tax-invoice/issue" -> "taxinvoice/issue";
        default -> {
            if (path.startsWith("/permissions/"))
                yield "permission/employee-permissions";
            String group = path.split("/")[1].replace("employees", "employee").replace("tax-invoice",
                    "taxinvoice");
            yield group + "/" + (path.endsWith("/list") ? "list"
                    : path.endsWith("/new") || path.endsWith("/edit") ? "form" : "detail");
        }
        };
    }
}
