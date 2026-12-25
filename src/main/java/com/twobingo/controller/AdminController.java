package com.twobingo.controller;

import com.twobingo.dto.CleanupStatus;
import com.twobingo.exceptions.AuthException;
import com.twobingo.exceptions.ForbiddenException;
import com.twobingo.model.User;
import com.twobingo.service.AccessService;
import com.twobingo.service.CleanupService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Administration (TB-16). Every endpoint must start with {@link AccessService#resolveAdmin(String)}. */
@RestController
@RequestMapping("/api/twobingo/admin")
public class AdminController {

    private static final Logger logger = LoggerFactory.getLogger(AdminController.class);

    private final AccessService accessService;
    private final CleanupService cleanupService;

    public AdminController(AccessService accessService, CleanupService cleanupService) {
        this.accessService = accessService;
        this.cleanupService = cleanupService;
    }

    /** The old grids and accounts that a cleanup would delete now. */
    @GetMapping("/cleanup")
    public ResponseEntity<CleanupStatus> getCleanupStatus(@RequestHeader("Authorization") String token)
            throws AuthException, ForbiddenException {
        accessService.resolveAdmin(token);
        return ResponseEntity.ok(cleanupService.getStatus());
    }

    /** Run the cleanup now, also when the automatic cleanup is off. */
    @PostMapping("/cleanup")
    public ResponseEntity<CleanupStatus.Run> runCleanup(@RequestHeader("Authorization") String token)
            throws AuthException, ForbiddenException {
        User admin = accessService.resolveAdmin(token);
        logger.info("Cleanup started by the admin (user {})", admin.getId());
        return ResponseEntity.ok(CleanupStatus.Run.of(cleanupService.run(false)));
    }
}
