package com.example.ERPsystem;

import java.util.*;
import org.springframework.web.bind.annotation.*;
import com.example.ERPsystem.Access.User;

@RestController
@RequestMapping("/api/admin/permissions")
class PermissionController {
    private final PermissionService service;

    PermissionController(PermissionService service) {
        this.service = service;
    }

    @GetMapping("/meta")
    Object meta(@RequestAttribute User user) {
        return service.meta(user);
    }

    @GetMapping("/employee/{n}")
    Map<String, Object> grants(@RequestAttribute User user, @PathVariable long n) {
        return service.grants(user, n);
    }

    @PostMapping("/grant")
    void grant(@RequestAttribute User user, @RequestBody Map<String, Object> b) {
        service.grant(user, b);
    }

    @PostMapping("/grant/{n}/revoke")
    void revoke(@RequestAttribute User user, @PathVariable long n) {
        service.revoke(user, n);
    }

    @PostMapping("/rules")
    void add(@RequestAttribute User user, @RequestBody Map<String, Object> b) {
        service.add(user, b);
    }

    @PostMapping("/rules/{n}/edit")
    void edit(@RequestAttribute User user, @PathVariable long n, @RequestBody Map<String, Object> b) {
        service.edit(user, n, b);
    }

    @PostMapping("/rules/{n}/delete")
    void delete(@RequestAttribute User user, @PathVariable long n) {
        service.delete(user, n);
    }
}
