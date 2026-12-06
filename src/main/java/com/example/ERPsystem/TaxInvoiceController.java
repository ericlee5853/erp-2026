package com.example.ERPsystem;

import java.util.*;
import org.springframework.web.bind.annotation.*;
import com.example.ERPsystem.Access.User;

@RestController
@RequestMapping("/api/finance/tax-invoices")
class TaxInvoiceController {
    private final TaxInvoiceService service;

    TaxInvoiceController(TaxInvoiceService service) {
        this.service = service;
    }

    @GetMapping("/new")
    Object init(@RequestAttribute User user) {
        return service.init(user);
    }

    @GetMapping
    List<Map<String, Object>> list(@RequestAttribute User user, @RequestParam Map<String, String> q) {
        return service.list(user, q);
    }

    @GetMapping("/{n}")
    Object detail(@RequestAttribute User user, @PathVariable long n) {
        return service.detail(user, n);
    }

    @PostMapping("/issue")
    Object issue(@RequestAttribute User user, @RequestBody Map<String, Object> b) {
        return service.issue(user, b);
    }

    @PostMapping("/{n}/refresh")
    Object refresh(@RequestAttribute User user, @PathVariable long n) {
        return service.refresh(user, n);
    }
}
