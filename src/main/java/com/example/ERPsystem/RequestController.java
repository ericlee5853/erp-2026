package com.example.ERPsystem;

import java.util.*;
import org.springframework.web.bind.annotation.*;
import com.example.ERPsystem.Access.User;

@RestController
@RequestMapping("/api")
class RequestController {
    private final RequestService service;

    RequestController(RequestService service) {
        this.service = service;
    }

    @GetMapping("/leave/my")
    Object summary(@RequestAttribute User user) {
        return service.summary(user);
    }

    @GetMapping("/{kind:leave|asset}/{n:[0-9]+}")
    Object detail(@RequestAttribute User user, @PathVariable String kind, @PathVariable long n) {
        return service.detail(user, kind, n);
    }

    @GetMapping("/leave/list")
    Object leaveList(@RequestAttribute User user, @RequestParam Map<String, String> q) {
        return service.leaveList(user, q);
    }

    @GetMapping("/leave/approvals")
    Object leaves(@RequestAttribute User user) {
        return service.leaves(user);
    }

    @GetMapping("/asset/my")
    Object assets(@RequestAttribute User user) {
        return service.assets(user);
    }

    @GetMapping("/asset/approvals")
    Object approvals(@RequestAttribute User user) {
        return service.approvals(user);
    }

    @PostMapping("/leave/new")
    Object leave(@RequestAttribute User user, @RequestBody Map<String, Object> b) {
        return service.leave(user, b);
    }

    @PostMapping("/asset/new")
    Object asset(@RequestAttribute User user, @RequestBody Map<String, Object> b) {
        return service.asset(user, b);
    }

    @PostMapping("/{kind:leave|asset}/{n}/{action:approve|reject|status}")
    Object decide(@RequestAttribute User user, @PathVariable String kind, @PathVariable long n,
            @PathVariable String action, @RequestBody(required = false) Map<String, Object> b) {
        return service.decide(user, kind, n, action, b);
    }
}
