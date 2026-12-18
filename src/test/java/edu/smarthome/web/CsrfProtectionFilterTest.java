package edu.smarthome.web;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.mock.web.MockHttpSession;

class CsrfProtectionFilterTest {

  @Test
  void postWithoutTokenIsRejected() throws Exception {
    CsrfProtectionFilter filter = new CsrfProtectionFilter();
    MockHttpServletRequest request = new MockHttpServletRequest();
    request.setMethod("POST");
    MockHttpServletResponse response = new MockHttpServletResponse();

    filter.doFilter(request, response, new MockFilterChain());

    assertEquals(403, response.getStatus());
  }

  @Test
  void postWithSessionTokenIsAllowed() throws Exception {
    CsrfProtectionFilter filter = new CsrfProtectionFilter();
    MockHttpSession session = new MockHttpSession();
    session.setAttribute(CsrfProtectionFilter.TOKEN_ATTRIBUTE, "test-token");
    MockHttpServletRequest request = new MockHttpServletRequest();
    request.setMethod("POST");
    request.setSession(session);
    request.addParameter("_csrf", "test-token");
    MockHttpServletResponse response = new MockHttpServletResponse();

    filter.doFilter(request, response, new MockFilterChain());

    assertEquals(200, response.getStatus());
    assertNotNull(request.getSession(false));
  }
}
