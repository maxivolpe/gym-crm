package com.gymcrm.web.security;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Marca el parametro {@link Credentials} de un metodo de controller para que
 * {@link BasicAuthArgumentResolver} lo resuelva decodificando la cabecera
 * {@code Authorization: Basic ...} del request, en vez de tratarlo como un {@code @RequestBody}.
 * Evita repetir el parseo de la cabecera en cada uno de los 15 endpoints protegidos (Nota 3).
 */
@Target(ElementType.PARAMETER)
@Retention(RetentionPolicy.RUNTIME)
public @interface AuthPrincipal {
}
