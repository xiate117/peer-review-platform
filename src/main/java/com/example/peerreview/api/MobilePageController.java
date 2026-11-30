package com.example.peerreview.api;

import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;

@Controller
public class MobilePageController {

    @GetMapping({"/m", "/m/", "/mobile", "/mobile/"})
    public String mobile() {
        return "forward:/index.html";
    }
}
