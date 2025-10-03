package com.TaskFlow.auth.config.security;

import com.TaskFlow.auth.application.repository.JwtTokenProvider;
import com.aut_jwt.aut_jwt.config.secrets.JwtProperties;
import com.aut_jwt.aut_jwt.dto.jwt.UserPrincipal;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.SignatureAlgorithm;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.stereotype.Component;

import java.util.*;

@Component
public class JwtTokenProviderImp implements JwtTokenProvider {
    private  final JwtProperties jwtProperties;
    private String token;


    public JwtTokenProviderImp(JwtProperties jwtProperties) {
        this.jwtProperties = jwtProperties;
    }

    public String createToken(String username, Authentication auth ){
        Map<String, Object> claimsAll = getClaimFromAuth((Authentication) auth);
        return Jwts.builder()
                .setClaims(claimsAll)
                .setSubject(username)
                .setIssuer(jwtProperties.getIssuer())
                .setIssuedAt(new Date())
                .setExpiration(new Date(System.currentTimeMillis() + 1000 * 60 * 60 * 10))
                .signWith(SignatureAlgorithm.HS256, jwtProperties.getSecret())
                .compact();
    }
    @Override
    public boolean validateToken(String token) {
        Jwts.parserBuilder()
                .requireIssuer(jwtProperties.getIssuer())
                .setSigningKey(jwtProperties.getSecret())
                .build()
                .parseClaimsJws(token); // lanza JwtException si no es válido
        return true;
    }

    @Override
    public String resolveToken(HttpServletRequest request){
        String auth = request.getHeader("Authorization");
        if (auth != null && auth.regionMatches(true, 0, "Bearer ", 0, 7)) {
            String token = auth.substring(7).trim();
            return token.isEmpty() ? null : token;
        }
        return null;
    }

    @Override
    public Claims getAllClaims(String token) {

        return Jwts.parserBuilder()
                .setSigningKey(jwtProperties.getSecret())
                .build()
                .parseClaimsJws(token)
                .getBody();
    }

    @Override
    public Authentication getAuthentication(Claims claims){
        // RBAC: roles desde "roles" (lista) o "role" (único)
        List<String> roles = Optional.ofNullable(claims.get("roles"))
                .map(v -> (v instanceof List<?> l) ? l.stream().map(String::valueOf).toList()
                        : List.of(String.valueOf(v)))
                .orElseGet(() -> {
                    String r = claims.get("role", String.class);
                    return r != null ? List.of(r) : List.of();
                });
        List<SimpleGrantedAuthority> authorities =
                roles.stream()
                        .map(r -> r.startsWith("ROLE_") ? r : "ROLE_" + r)
                        .map(SimpleGrantedAuthority::new)
                        .toList();

        // ABAC/mixto: atributos en el principal (si los usa)
        Map<String, Object> attrs = Map.of(
                "department", Optional.ofNullable(claims.get("department")).orElse(""),
                "level", Optional.ofNullable(claims.get("level")).orElse(""),
                "canDelete", Optional.ofNullable(claims.get("canDelete")).orElse(false),
                "trusted", Optional.ofNullable(claims.get("trusted")).orElse(false)
        );
        var principal = new UserPrincipal(claims.getSubject(), attrs);

        return new UsernamePasswordAuthenticationToken(principal, null, authorities);

    }

    private boolean isTokenExpired(String token) {
        try {
            Date expiration = getAllClaims(token).getExpiration();
            return expiration.before(new Date());
        } catch (JwtException e) {
            return true; // If there's an error parsing the token, consider it expired
        }
    }

    private  Map<String, Object> getClaimFromAuth(Authentication auth) {
        Map<String, Object> claims = new HashMap<>();
        List<String> roles = new ArrayList<>();
        List<String> permissions = new ArrayList<>();
        System.out.println("Authorities: " + auth.getAuthorities());

        auth.getAuthorities().forEach(authority -> {
            String auth_value = authority.getAuthority();
            if (auth_value.startsWith("ROLE_")) {
                roles.add(auth_value);
            } else {
                permissions.add(auth_value);
            }
        });
        claims.put("roles", roles);
        claims.put("permissions", permissions);
        return claims;
    }
}
