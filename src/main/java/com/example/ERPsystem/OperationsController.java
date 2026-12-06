package com.example.ERPsystem;

import java.util.*;
import org.springframework.web.bind.annotation.*;
import com.example.ERPsystem.Access.User;

@RestController
@RequestMapping("/api")
class OperationsController {
    private final OperationsService service;

    OperationsController(OperationsService service) {
        this.service = service;
    }

    @GetMapping("/board/list")
    Object board(@RequestParam Map<String, String> q) {
        return service.board(q);
    }

    @GetMapping("/board/{n}")
    Object read(@RequestAttribute User user, @PathVariable long n) {
        return service.read(user, n);
    }

    @PostMapping("/board/new")
    Object create(@RequestAttribute User user, @RequestBody Map<String, Object> b) {
        return service.create(user, b);
    }

    @PostMapping("/board/{n}/{action:edit|delete|pin}")
    Object change(@RequestAttribute User user, @PathVariable long n, @PathVariable String action,
            @RequestBody(required = false) Map<String, Object> b) {
        return service.change(user, n, action, b);
    }

    @GetMapping("/items/options")
    Object options(@RequestAttribute User user) {
        return service.options(user);
    }

    @GetMapping("/items")
    List<Map<String, Object>> items(@RequestAttribute User user, @RequestParam Map<String, String> q) {
        return service.items(user, q);
    }

    @GetMapping("/purchase/orders")
    List<Map<String, Object>> orders(@RequestAttribute User user, @RequestParam Map<String, String> q) {
        return service.orders(user, q);
    }

    @GetMapping("/purchase/orders/{n}")
    Object orderDetail(@RequestAttribute User user, @PathVariable long n) {
        return service.orderDetail(user, n);
    }

    @PostMapping("/purchase/orders/new")
    Object order(@RequestAttribute User user, @RequestBody Map<String, Object> b) {
        return service.order(user, b);
    }

    @PostMapping("/purchase/orders/{n}/receive")
    Object receive(@RequestAttribute User user, @PathVariable long n, @RequestBody Map<String, Object> b) {
        return service.receive(user, n, b);
    }
}
