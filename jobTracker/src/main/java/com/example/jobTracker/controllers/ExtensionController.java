package com.example.jobTracker.controllers;

import com.example.jobTracker.dtos.ExtensionConnectResponse;
import com.example.jobTracker.dtos.ExtensionJobRequest;
import com.example.jobTracker.dtos.ExtensionJobResponse;
import com.example.jobTracker.dtos.ExtensionStatusResponse;
import com.example.jobTracker.entities.UserEntity;
import com.example.jobTracker.services.ExtensionService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.net.URI;
import java.util.UUID;

/**
 * The browser extension. Connecting (and disconnecting every browser) is done
 * on the website, with the login token. The rest is called by the extension
 * with its own token; see CustomAuthenticationFilter for which paths allow it.
 */
@RestController
@RequestMapping(ExtensionController.BASE)
@RequiredArgsConstructor
public class ExtensionController {

    public static final String BASE = "/api/extension";
    /** Request attribute with the id of the extension token used, when the request came from the extension. */
    public static final String TOKEN_ID_ATTRIBUTE = "trackr.extensionTokenId";

    private final ExtensionService extensionService;

    @PostMapping("/connect")
    public ResponseEntity<?> connect(@AuthenticationPrincipal UserEntity user) {
        return ResponseEntity.ok(new ExtensionConnectResponse(extensionService.connect(user)));
    }

    @GetMapping("/status")
    public ResponseEntity<?> status(@AuthenticationPrincipal UserEntity user) {
        return ResponseEntity.ok(new ExtensionStatusResponse(extensionService.connections(user)));
    }

    @PostMapping("/disconnect-all")
    public ResponseEntity<?> disconnectAll(@AuthenticationPrincipal UserEntity user) {
        extensionService.disconnectAll(user);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/me")
    public ResponseEntity<?> me(@AuthenticationPrincipal UserEntity user) {
        return ResponseEntity.ok(extensionService.me(user));
    }

    @PostMapping("/jobs")
    public ResponseEntity<?> addJob(@RequestBody @Valid ExtensionJobRequest request, @AuthenticationPrincipal UserEntity user) {
        ExtensionJobResponse added = extensionService.addJob(request, user);
        return ResponseEntity.created(URI.create("/api/job/" + added.job().getJobId())).body(added);
    }

    /** The extension forgets its token: "Disconnect" in the extension. */
    @PostMapping("/disconnect")
    public ResponseEntity<?> disconnect(HttpServletRequest request) {
        if (request.getAttribute(TOKEN_ID_ATTRIBUTE) instanceof UUID tokenId) extensionService.disconnect(tokenId);
        return ResponseEntity.noContent().build();
    }
}
