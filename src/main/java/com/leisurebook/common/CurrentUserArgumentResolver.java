package com.leisurebook.common;

import com.leisurebook.catalog.UserService;
import org.springframework.core.MethodParameter;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.bind.support.WebDataBinderFactory;
import org.springframework.web.context.request.NativeWebRequest;
import org.springframework.web.method.support.HandlerMethodArgumentResolver;
import org.springframework.web.method.support.ModelAndViewContainer;

/**
 * Fills every controller parameter marked with @CurrentUser with the id from the X-User-Id header.
 * Missing header, not a number, or unknown user → 401 UNAUTHORIZED.
 * Registered in WebConfig.
 */
@Component
public class CurrentUserArgumentResolver implements HandlerMethodArgumentResolver {

    public static final String HEADER = "X-User-Id";

    private final UserService userService;

    public CurrentUserArgumentResolver(UserService userService) {
        this.userService = userService;
    }

    // Spring asks this for each controller parameter: "is this one yours?"
    @Override
    public boolean supportsParameter(MethodParameter parameter) {
        return parameter.hasParameterAnnotation(CurrentUser.class);
    }

    // Spring calls this only when supportsParameter returned true. The return value goes into the parameter.
    @Override
    public Long resolveArgument(MethodParameter parameter, ModelAndViewContainer mavContainer,
                                NativeWebRequest webRequest, WebDataBinderFactory binderFactory) {
        String header = webRequest.getHeader(HEADER);

        // Check 1: the header is there
        if (header == null || header.isBlank()) {
            throw unauthorized("Missing X-User-Id header.");
        }

        // Check 2: it is a number
        long userId;
        try {
            userId = Long.parseLong(header.trim());
        } catch (NumberFormatException e) {
            throw unauthorized("X-User-Id must be a number.");
        }

        // Check 3: the user exists
        if (!userService.exists(userId)) {
            throw unauthorized("Unknown user " + userId + ".");
        }

        return userId;
    }

    private static ApiException unauthorized(String message) {
        return new ApiException(HttpStatus.UNAUTHORIZED, "UNAUTHORIZED", message);
    }
}
