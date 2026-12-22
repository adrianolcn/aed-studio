package com.aedstudio.config;

import com.aedstudio.model.User;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.stereotype.Service;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.util.Arrays;
import java.util.Base64;
import java.util.Date;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;

@Slf4j
@Service
@RequiredArgsConstructor
public class JwtService {

    // Valores que já apareceram em arquivos públicos do repositório: nunca servem para assinar tokens.
    private static final Set<String> PUBLIC_SECRETS = Set.of(
            "dev-secret-min-32-chars-change-in-prod",
            "TROQUE_POR_UMA_CHAVE_SECRETA_LONGA_E_ALEATORIA_DE_AO_MENOS_256_BITS",
            "gere_uma_chave_com_64_bytes_em_base64");
    private static final Profiles DEVELOPMENT = Profiles.of("(dev | test | e2e) & !prod");

    @Value("${jwt.secret}")
    private String secretKey;

    @Value("${jwt.expiration-ms}")
    private long accessTokenExpirationMs;

    private final Environment environment;

    @PostConstruct
    void validateSecret() {
        if (secretKey == null || secretKey.isBlank() || PUBLIC_SECRETS.contains(secretKey.trim())) {
            if (!environment.acceptsProfiles(DEVELOPMENT)) {
                throw new IllegalStateException(
                        "JWT_SECRET próprio é obrigatório fora dos perfis dev, test e e2e (perfis ativos: "
                                + Arrays.toString(environment.getActiveProfiles())
                                + "). Gere um com: openssl rand -base64 64");
            }
            byte[] random = new byte[64];
            new SecureRandom().nextBytes(random);
            secretKey = Base64.getEncoder().encodeToString(random);
            log.warn("JWT_SECRET não definido: usando uma chave aleatória que vale só até a aplicação reiniciar.");
        }
        if (secretKey.getBytes(StandardCharsets.UTF_8).length < 32) {
            throw new IllegalStateException("JWT_SECRET deve ter ao menos 32 bytes");
        }
    }

    public String generateAccessToken(User user) {
        Map<String, Object> claims = new HashMap<>();
        claims.put("role", user.getRole().name());
        claims.put("userId", user.getId());
        return buildToken(claims, user.getEmail(), accessTokenExpirationMs);
    }

    public String generateRefreshToken(User user) {
        return buildToken(Map.of("type", "refresh"), user.getEmail(), accessTokenExpirationMs);
    }

    private String buildToken(Map<String, Object> claims, String subject, long expirationMs) {
        Date now = new Date();
        return Jwts.builder()
                .claims(claims)
                .subject(subject)
                .issuedAt(now)
                .expiration(new Date(now.getTime() + expirationMs))
                .signWith(getSigningKey(), Jwts.SIG.HS256)
                .compact();
    }

    public boolean isTokenValid(String token, String email) {
        return email.equals(extractEmail(token)) && !isTokenExpired(token);
    }

    public boolean isTokenExpired(String token) {
        return extractExpiration(token).before(new Date());
    }

    public String extractEmail(String token) {
        return extractClaim(token, Claims::getSubject);
    }

    public String extractRole(String token) {
        return extractClaim(token, claims -> claims.get("role", String.class));
    }

    public Date extractExpiration(String token) {
        return extractClaim(token, Claims::getExpiration);
    }

    public long extractExpiresIn(String token) {
        return Math.max(0, extractExpiration(token).getTime() - System.currentTimeMillis());
    }

    public <T> T extractClaim(String token, Function<Claims, T> resolver) {
        return resolver.apply(extractAllClaims(token));
    }

    private Claims extractAllClaims(String token) {
        return Jwts.parser()
                .verifyWith(getSigningKey())
                .build()
                .parseSignedClaims(token)
                .getPayload();
    }

    private SecretKey getSigningKey() {
        return Keys.hmacShaKeyFor(secretKey.getBytes(StandardCharsets.UTF_8));
    }
}
