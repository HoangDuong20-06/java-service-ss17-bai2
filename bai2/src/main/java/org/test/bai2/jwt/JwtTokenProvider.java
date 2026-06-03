package org.test.bai2.jwt;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.SignatureAlgorithm;
import io.jsonwebtoken.security.Keys;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.stereotype.Component;

import java.security.Key;
import java.util.Date;

@Component
public class JwtTokenProvider {
    private final String JWT_SECRET = "ChuoiBiMatNàyPhaiCoDoDaiTren32KyTuMoiDapUngDuocChuanMahoaBanNhe";
    private final long JWT_EXPIRATION = 86400000L;
    private final Key key = Keys.hmacShaKeyFor(JWT_SECRET.getBytes());
    public String generateToken(String username) {
        Date now = new Date();
        Date expiryDate = new Date(now.getTime() + JWT_EXPIRATION);

        return Jwts.builder()
                .setSubject(username)
                .setIssuedAt(now)
                .setExpiration(expiryDate)
                .signWith(key, SignatureAlgorithm.HS256)
                .compact();
    }
    public String getUsernameFromJWT(String token) {
        Claims claims = Jwts.parserBuilder()
                .setSigningKey(key)
                .build()
                .parseClaimsJws(token)
                .getBody();
        return claims.getSubject();
    }
    public boolean validateToken(String authToken, UserDetails userDetails) {
        try {
            Claims claims = Jwts.parserBuilder()
                    .setSigningKey(key)
                    .build()
                    .parseClaimsJws(authToken)
                    .getBody();

            String usernameInToken = claims.getSubject();
            boolean isTokenExpired = claims.getExpiration().before(new Date());
            return (usernameInToken.equals(userDetails.getUsername()) && !isTokenExpired);
        } catch (JwtException | IllegalArgumentException e) {
            return false;
        }
    }
}
