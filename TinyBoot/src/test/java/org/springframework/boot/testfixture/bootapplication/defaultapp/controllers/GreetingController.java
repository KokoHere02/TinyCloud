package org.springframework.boot.testfixture.bootapplication.defaultapp.controllers;

import java.util.Map;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.testfixture.bootapplication.defaultapp.DefaultApplication.GreetingService;
import org.springframework.stereotype.Controller;
import org.springframework.web.annotations.RequestMapping;
import org.springframework.web.annotations.ResponseBody;

@Controller
public class GreetingController {
    @Autowired private GreetingService service;

    @RequestMapping("/boot/greeting") @ResponseBody
    public Map<String, String> greeting() { return Map.of("message", service.greeting()); }
}
