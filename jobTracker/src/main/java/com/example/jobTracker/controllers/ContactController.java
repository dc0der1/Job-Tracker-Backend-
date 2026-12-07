package com.example.jobTracker.controllers;

import com.example.jobTracker.dtos.ContactRequest;
import com.example.jobTracker.security.ClientIpFilter;
import com.example.jobTracker.security.TurnstileVerifier;
import com.example.jobTracker.services.ContactService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

/** The contact form on the website. Open to everyone; Turnstile and a rate limit keep spam out. */
@RestController
@RequiredArgsConstructor
public class ContactController {

    public static final String PATH = "/api/contact";

    private final ContactService contactService;
    private final TurnstileVerifier turnstile;

    @PostMapping(PATH)
    public ResponseEntity<Void> contact(@RequestBody @Valid ContactRequest request, HttpServletRequest http) {
        turnstile.verify(request.turnstileToken(), ClientIpFilter.of(http));
        contactService.send(request);
        return ResponseEntity.noContent().build();
    }
}
