package com.seoulection.demo.adapter.in.web;

import com.seoulection.demo.application.port.out.DemoFaceProfileRepository;
import com.seoulection.demo.domain.entity.DemoFaceProfile;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/** 공개 — /start 의 데모 얼굴 목록. 점수는 내려주지 않는다(운영 예시값이라 화면에 보일 이유가 없다). */
@RestController
@RequestMapping("/api/v1/demo-faces")
@RequiredArgsConstructor
public class DemoFaceController {

    private final DemoFaceProfileRepository repository;

    public record Profile(String code, String label, String imageUrl, String primaryConcern) {
        static Profile from(DemoFaceProfile p) {
            return new Profile(p.code(), p.label(), p.imageUrl(), p.primaryConcern().orElse(null));
        }
    }

    public record Response(List<Profile> profiles) {
    }

    @GetMapping
    public Response list() {
        return new Response(repository.findActiveOrdered().stream().map(Profile::from).toList());
    }
}
