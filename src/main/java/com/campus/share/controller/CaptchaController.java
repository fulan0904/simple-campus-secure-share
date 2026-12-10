package com.campus.share.controller;

import com.campus.share.service.CaptchaService;
import jakarta.servlet.http.HttpSession;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Base64;
import java.util.Map;

/**
 * 验证码图片接口。
 */
@RestController
public class CaptchaController {

    private final CaptchaService captchaService;

    public CaptchaController(CaptchaService captchaService) {
        this.captchaService = captchaService;
    }

    @GetMapping("/captcha")
    public ResponseEntity<byte[]> image(HttpSession session) {
        CaptchaService.CaptchaData data = captchaService.getCurrent(session);
        if (data == null) {
            data = captchaService.generate();
            captchaService.save(session, data);
        }
        return ResponseEntity.ok()
                .contentType(MediaType.IMAGE_PNG)
                .cacheControl(CacheControl.noStore())
                .body(data.getImage());
    }

    /** 换一张：重新生成并返回新的提示语。 */
    @GetMapping("/captcha/refresh")
    public Map<String, String> refresh(HttpSession session) {
        CaptchaService.CaptchaData data = captchaService.generate();
        captchaService.save(session, data);
        return Map.of(
                "tip", data.getTip(),
                "image", Base64.getEncoder().encodeToString(data.getImage()));
    }
}
