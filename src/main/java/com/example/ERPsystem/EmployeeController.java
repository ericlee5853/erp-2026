package com.example.ERPsystem;

import java.util.*;
import org.springframework.web.bind.annotation.*;
import com.example.ERPsystem.Access.User;
import jakarta.servlet.http.*;

@RestController
@RequestMapping("/api")
class EmployeeController {
    private final EmployeeService service;

    EmployeeController(EmployeeService service) {
        this.service = service;
    }

    @PostMapping("/login")
    Object login(@RequestBody Map<String, Object> b, HttpServletRequest req) {
        return service.login(b, req);
    }

    @PostMapping("/logout")
    void logout(HttpSession session) {
        service.logout(session);
    }

    @GetMapping("/me")
    Object me(@RequestAttribute User user) {
        return service.me(user);
    }

    @PostMapping("/mypage")
    Object profile(@RequestAttribute User user, @RequestBody Map<String, Object> b) {
        return service.profile(user, b);
    }

    @GetMapping("/org/codes")
    Object org() {
        return service.org();
    }

    @GetMapping("/employee/list")
    List<Map<String, Object>> list(@RequestAttribute User user, @RequestParam Map<String, String> q) {
        return service.list(user, q);
    }

    @GetMapping("/employee/{n}")
    Object detail(@RequestAttribute User user, @PathVariable long n) {
        return service.detail(user, n);
    }

    @PostMapping("/employee/new")
    Object create(@RequestAttribute User user, @RequestBody Map<String, Object> b) {
        return service.create(user, b);
    }

    @PostMapping("/employee/{n}/edit")
    Object edit(@RequestAttribute User user, @PathVariable long n, @RequestBody Map<String, Object> b) {
        return service.edit(user, n, b);
    }

    @PostMapping("/employee/{n}/salary")
    Object salary(@RequestAttribute User user, @PathVariable long n, @RequestBody Map<String, Object> b) {
        return service.salary(user, n, b);
    }
}
