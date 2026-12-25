package io.github.prottayray.guardian.server.model;

import io.github.prottayray.guardian.server.enums.ErrorCode;
import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

// Names the errors that are particular to an endpoint. The OpenAPI document adds the ones that follow from its form.
@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
@Documented
public @interface ApiErrors {

    ErrorCode[] value();
}
