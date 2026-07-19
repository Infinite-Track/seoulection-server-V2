package com.seoulection.product.presentation;

import com.seoulection.product.application.service.HomeService;
import com.seoulection.product.presentation.dto.response.HomeResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/home")
@RequiredArgsConstructor
public class HomeController {

    private final HomeService homeService;

    @GetMapping
    public HomeResponse getHome() {
        return HomeResponse.from(homeService.getHome());
    }
}
