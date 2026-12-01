package com.leisurebook.common;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Exists only in tests (src/test): no real endpoint uses @CurrentUser before Step 2.
 * A top-level class in src/test is found by component scanning, so no @Import is needed
 * and all test classes keep the same setup.
 */
@RestController
public class CurrentUserTestController {

    @GetMapping("/test/current-user")
    Long currentUser(@CurrentUser Long userId) {
        return userId;
    }
}
