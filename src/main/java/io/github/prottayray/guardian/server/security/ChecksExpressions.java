package io.github.prottayray.guardian.server.security;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/*
 * The endpoint always checks or tries a whole flow, so it is refused before its body is read when somebody has too
 * many.
 */
@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
public @interface ChecksExpressions {}
