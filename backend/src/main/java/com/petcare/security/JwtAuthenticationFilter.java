package com.petcare.security;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.petcare.common.enums.UserRole;
import com.petcare.common.util.JwtUtils;
import com.petcare.entity.GroomerProfile;
import com.petcare.entity.SysUser;
import com.petcare.mapper.GroomerProfileMapper;
import com.petcare.mapper.SysUserMapper;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.List;

@Component
@RequiredArgsConstructor
public class JwtAuthenticationFilter extends OncePerRequestFilter {

    private static final String BEARER_PREFIX = "Bearer ";

    private final JwtUtils jwtUtils;
    private final SysUserMapper sysUserMapper;
    private final GroomerProfileMapper groomerProfileMapper;

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
            throws ServletException, IOException {
        String header = request.getHeader(HttpHeaders.AUTHORIZATION);
        if (StringUtils.hasText(header) && header.startsWith(BEARER_PREFIX)) {
            String token = header.substring(BEARER_PREFIX.length()).trim();
            try {
                Claims claims = jwtUtils.parseClaims(token);
                if (JwtUtils.TOKEN_TYPE_ACCESS.equals(claims.get("tokenType", String.class))) {
                    Long userId = Long.parseLong(claims.getSubject());
                    SysUser user = sysUserMapper.selectById(userId);
                    if (user != null && Integer.valueOf(1).equals(user.getStatus())) {
                        Integer tokenVersion = jwtUtils.extractTokenVersion(claims);
                        int currentVersion = user.getTokenVersion() == null ? 1 : user.getTokenVersion();
                        if (tokenVersion != null && tokenVersion == currentVersion) {
                            Long groomerId = null;
                            if (UserRole.GROOMER.name().equals(user.getRole())) {
                                GroomerProfile gp = groomerProfileMapper.selectOne(
                                        new LambdaQueryWrapper<GroomerProfile>()
                                                .eq(GroomerProfile::getUserId, user.getId())
                                                .last("LIMIT 1")
                                );
                                if (gp != null) {
                                    groomerId = gp.getId();
                                }
                            }
                            LoginUser loginUser = new LoginUser(
                                    user.getId(),
                                    user.getUsername(),
                                    user.getNickname(),
                                    user.getRole(),
                                    groomerId
                            );
                            UsernamePasswordAuthenticationToken auth = new UsernamePasswordAuthenticationToken(
                                    loginUser,
                                    null,
                                    List.of(new SimpleGrantedAuthority("ROLE_" + user.getRole()))
                            );
                            SecurityContextHolder.getContext().setAuthentication(auth);
                        }
                    }
                }
            } catch (JwtException | IllegalArgumentException ignored) {
                SecurityContextHolder.clearContext();
            }
        }
        filterChain.doFilter(request, response);
    }
}
