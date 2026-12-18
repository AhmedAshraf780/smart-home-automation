package edu.smarthome.web;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.UUID;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

@Component
public class CsrfProtectionFilter extends OncePerRequestFilter {

  public static final String TOKEN_ATTRIBUTE = "CSRF_TOKEN";

  @Override
  protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
      FilterChain chain) throws ServletException, IOException {
    HttpSession session = request.getSession(true);
    String expected = (String) session.getAttribute(TOKEN_ATTRIBUTE);
    if (expected == null) {
      expected = UUID.randomUUID().toString();
      session.setAttribute(TOKEN_ATTRIBUTE, expected);
    }

    if ("POST".equalsIgnoreCase(request.getMethod())) {
      String supplied = request.getParameter("_csrf");
      if (supplied == null || !MessageDigest.isEqual(
          expected.getBytes(StandardCharsets.UTF_8),
          supplied.getBytes(StandardCharsets.UTF_8))) {
        response.sendError(HttpServletResponse.SC_FORBIDDEN);
        return;
      }
    }
    chain.doFilter(request, response);
  }
}
