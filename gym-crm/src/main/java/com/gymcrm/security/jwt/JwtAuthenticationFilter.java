package com.gymcrm.security.jwt;

import com.gymcrm.security.AuthenticatedUser;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpHeaders;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.AuthorityUtils;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.List;

/**
 * Autentica cada request a partir de la cabecera {@code Authorization: Bearer <jwt>}: si el token es
 * valido y no fue revocado, deja un {@link AuthenticatedUser} en el {@code SecurityContext}.
 *
 * <p>Este filtro NUNCA rechaza el request por su cuenta. Un token ausente, vencido, adulterado o
 * revocado simplemente deja el request sin autenticar, y es el resto de la cadena de Spring Security
 * el que decide: un endpoint protegido responde 401 (via {@code RestAuthenticationEntryPoint}), uno
 * publico (alta de perfil, login) sigue funcionando aunque el cliente mande un token vencido.</p>
 *
 * <p>No es un {@code @Component} a proposito: Spring Boot registraria como filtro del contenedor
 * todo bean de tipo {@code Filter}, y este debe correr SOLO dentro de la cadena de seguridad (la
 * instancia la crea {@code SecurityConfig}). Nunca loguea el token, solo el motivo del rechazo.</p>
 */
public class JwtAuthenticationFilter extends OncePerRequestFilter {

    private static final Logger log = LoggerFactory.getLogger(JwtAuthenticationFilter.class);
    private static final String BEARER_PREFIX = "Bearer ";
    private static final List<GrantedAuthority> AUTHORITIES = AuthorityUtils.createAuthorityList("ROLE_USER");

    private final JwtService jwtService;
    private final RevokedTokenStore revokedTokenStore;

    public JwtAuthenticationFilter(JwtService jwtService, RevokedTokenStore revokedTokenStore) {
        this.jwtService = jwtService;
        this.revokedTokenStore = revokedTokenStore;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
                                     FilterChain filterChain) throws ServletException, IOException {
        String token = resolveToken(request);
        if (token != null) {
            authenticate(token, request);
        }
        filterChain.doFilter(request, response);
    }

    private void authenticate(String token, HttpServletRequest request) {
        try {
            AuthenticatedUser user = jwtService.parse(token);
            if (revokedTokenStore.isRevoked(user.tokenId())) {
                throw new InvalidTokenException(InvalidTokenException.Reason.REVOKED, "Token revocado");
            }
            // Contexto nuevo en vez de mutar el compartido del thread (patron recomendado por Spring).
            SecurityContext context = SecurityContextHolder.createEmptyContext();
            context.setAuthentication(UsernamePasswordAuthenticationToken.authenticated(user, null, AUTHORITIES));
            SecurityContextHolder.setContext(context);
        } catch (InvalidTokenException e) {
            SecurityContextHolder.clearContext();
            log.warn("Token JWT rechazado ({}) en {} {}", e.getReason(), request.getMethod(), request.getRequestURI());
        }
    }

    /** El token de {@code Authorization: Bearer ...}; {@code null} si falta, es de otro esquema o viene vacio. */
    private String resolveToken(HttpServletRequest request) {
        String header = request.getHeader(HttpHeaders.AUTHORIZATION);
        if (header == null || !header.regionMatches(true, 0, BEARER_PREFIX, 0, BEARER_PREFIX.length())) {
            return null;
        }
        String token = header.substring(BEARER_PREFIX.length()).trim();
        return token.isEmpty() ? null : token;
    }
}
