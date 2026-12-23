package com.portal;
import io.jsonwebtoken.*;
import io.jsonwebtoken.security.Keys;
import jakarta.servlet.*;
import jakarta.servlet.http.*;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.*;
import javax.crypto.SecretKey;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.CommandLineRunner;
import org.springframework.context.annotation.*;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.*;
import org.springframework.web.filter.OncePerRequestFilter;

@Configuration
public class Security {
  private final SecretKey key;
  private final UserRepo users;
  public Security(@Value("${jwt.secret}") String secret, UserRepo users) {
    this.key = Keys.hmacShaKeyFor(secret.getBytes(StandardCharsets.UTF_8));
    this.users = users;
  }
  public String token(User u) {
    return Jwts.builder().subject(u.getEmail())
      .expiration(new Date(System.currentTimeMillis() + 86_400_000)).signWith(key).compact();
  }
  @Bean BCryptPasswordEncoder encoder() { return new BCryptPasswordEncoder(); }

  @Bean SecurityFilterChain chain(HttpSecurity http) throws Exception {
    var jwt = new OncePerRequestFilter() {
      protected void doFilterInternal(HttpServletRequest req, HttpServletResponse res, FilterChain next)
          throws ServletException, IOException {
        String h = req.getHeader("Authorization");
        if (h != null && h.startsWith("Bearer ")) {
          try {
            String email = Jwts.parser().verifyWith(key).build()
              .parseSignedClaims(h.substring(7)).getPayload().getSubject();
            users.findByEmail(email).ifPresent(u -> SecurityContextHolder.getContext().setAuthentication(
              new UsernamePasswordAuthenticationToken(email, null,
                List.of(new SimpleGrantedAuthority("ROLE_" + u.getRole())))));
          } catch (JwtException e) { SecurityContextHolder.clearContext(); }
        }
        next.doFilter(req, res);
      }
    };
    return http.csrf(c -> c.disable())
      .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
      .authorizeHttpRequests(a -> a
        .requestMatchers("/", "/index.html", "/error", "/api/auth/**").permitAll()
        .requestMatchers("/api/candidate/**").hasRole("CANDIDATE")
        .requestMatchers("/api/employer/**").hasRole("EMPLOYER")
        .requestMatchers("/api/admin/**").hasRole("ADMIN")
        .anyRequest().authenticated())
      .exceptionHandling(e -> e.authenticationEntryPoint(new HttpStatusEntryPoint(HttpStatus.UNAUTHORIZED)))
      .addFilterBefore(jwt, UsernamePasswordAuthenticationFilter.class).build();
  }

  @Bean CommandLineRunner admin(@Value("${admin.email}") String email, @Value("${admin.password}") String pw) {
    return args -> {
      if (email.isBlank() || pw.isBlank() || users.findByEmail(email).isPresent()) return;
      User u = new User(); u.setEmail(email); u.setPassword(encoder().encode(pw)); u.setRole("ADMIN"); users.save(u);
    };
  }
}
