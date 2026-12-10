package com.bharatair.controller;

import java.util.Map;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ResponseBody;

@Controller
public class HealthController {

    @GetMapping("/")
    @ResponseBody
    public Map<String, String> home() {
        return Map.of("message", "BharatAir Index Backend is running!");
    }

    @GetMapping("/docs")
    public String swaggerRedirect() {
        return "redirect:/swagger-ui.html";
    }
}
