package com.leisurebook.common;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Put on a controller parameter to get the id of the user who sent the request (the X-User-Id header).
 * CurrentUserArgumentResolver fills the value. Example: myOrders(@CurrentUser Long userId).
 */
@Target(ElementType.PARAMETER)
@Retention(RetentionPolicy.RUNTIME)
public @interface CurrentUser {
}
