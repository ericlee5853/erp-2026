package com.example.ERPsystem.auth;

import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
import jakarta.servlet.http.HttpServletRequest;

@Controller
public class AuthPageController {
    @GetMapping("/login")
    public String login(HttpServletRequest request, org.springframework.ui.Model model,
            @org.springframework.beans.factory.annotation.Value("${erp.demo:false}") boolean demo) {
        model.addAttribute("_csrf", request.getAttribute("_csrf"));
        model.addAttribute("demo", demo);
        if (request.getAttribute("user") == null)
            return "auth/login";
        request.setAttribute(org.springframework.web.servlet.View.RESPONSE_STATUS_ATTRIBUTE,
                org.springframework.http.HttpStatus.SEE_OTHER);
        return "redirect:/";
    }
}
