package org.delcom.proyek.framework.auth;

import com.vaadin.flow.server.VaadinRequest;
import com.vaadin.flow.server.VaadinResponse;
import com.vaadin.flow.server.VaadinService;
import com.vaadin.flow.server.VaadinSession;
import com.vaadin.flow.server.WrappedSession;
import jakarta.servlet.http.Cookie;
import org.delcom.proyek.domain.entity.User;
import org.delcom.proyek.domain.repository.IUserRepository;

import java.util.Optional;

/**
 * Manages authenticated user state across VaadinSession, HTTP session, and {@code cashflow_uid} cookie.
 */
public final class AuthSession {

    private static final String USER_ATTR = "cashflow_current_user_id";
    private static final String LOGGED_OUT_KEY = "cashflow_logged_out";
    private static final String UID_COOKIE_NAME = "cashflow_uid";
    private static final int COOKIE_MAX_AGE_SECONDS = 8 * 60 * 60;

    private AuthSession() {
    }

    /**
     * Stores authenticated user in session and response cookie.
     *
     * @param user authenticated user
     */
    public static void login(User user) {
        if (user == null) {
            return;
        }
        VaadinSession vaadinSession = VaadinSession.getCurrent();
        if (vaadinSession != null) {
            vaadinSession.setAttribute(USER_ATTR, user.getId());
            vaadinSession.setAttribute(LOGGED_OUT_KEY, Boolean.FALSE);
            WrappedSession httpSession = vaadinSession.getSession();
            if (httpSession != null) {
                httpSession.setAttribute(USER_ATTR, user.getId());
                httpSession.setAttribute(LOGGED_OUT_KEY, Boolean.FALSE);
            }
        }
        writeCookie(String.valueOf(user.getId()), COOKIE_MAX_AGE_SECONDS);
    }

    /**
     * Clears session attributes and expires the persistent cookie so refresh does not auto-login.
     */
    public static void logout() {
        VaadinSession vaadinSession = VaadinSession.getCurrent();
        if (vaadinSession != null) {
            vaadinSession.setAttribute(USER_ATTR, null);
            vaadinSession.setAttribute(LOGGED_OUT_KEY, Boolean.TRUE);
            WrappedSession httpSession = vaadinSession.getSession();
            if (httpSession != null) {
                httpSession.removeAttribute(USER_ATTR);
                httpSession.setAttribute(LOGGED_OUT_KEY, Boolean.TRUE);
            }
        }
        writeCookie("", 0);
    }

    /**
     * Retrieves and refreshes the current authenticated user, restoring from HTTP session or cookie if valid.
     *
     * @param userRepository repository to reload fresh user profile data
     * @return current user or empty if unauthenticated
     */
    public static Optional<User> currentUser(IUserRepository userRepository) {
        if (userRepository == null) {
            return Optional.empty();
        }
        Integer userId = resolveUserId();
        if (userId == null) {
            return Optional.empty();
        }
        Optional<User> found = userRepository.findById(userId);
        if (found.isEmpty()) {
            logout();
        }
        return found;
    }

    private static Integer resolveUserId() {
        VaadinSession vaadinSession = VaadinSession.getCurrent();
        if (vaadinSession != null) {
            if (Boolean.TRUE.equals(vaadinSession.getAttribute(LOGGED_OUT_KEY))) {
                return null;
            }
            Object attr = vaadinSession.getAttribute(USER_ATTR);
            if (attr instanceof Integer id) {
                return id;
            }
            WrappedSession httpSession = vaadinSession.getSession();
            if (httpSession != null) {
                if (Boolean.TRUE.equals(httpSession.getAttribute(LOGGED_OUT_KEY))) {
                    return null;
                }
                Object httpAttr = httpSession.getAttribute(USER_ATTR);
                if (httpAttr instanceof Integer id) {
                    vaadinSession.setAttribute(USER_ATTR, id);
                    return id;
                }
            }
        }
        return readUserIdFromCookie();
    }

    private static Integer readUserIdFromCookie() {
        VaadinRequest request = VaadinService.getCurrentRequest();
        if (request == null || request.getCookies() == null) {
            return null;
        }
        for (Cookie cookie : request.getCookies()) {
            if (UID_COOKIE_NAME.equals(cookie.getName())
                    && cookie.getValue() != null
                    && !cookie.getValue().isBlank()) {
                try {
                    int parsed = Integer.parseInt(cookie.getValue().trim());
                    VaadinSession session = VaadinSession.getCurrent();
                    if (session != null) {
                        session.setAttribute(USER_ATTR, parsed);
                    }
                    return parsed;
                } catch (NumberFormatException ignored) {
                    return null;
                }
            }
        }
        return null;
    }

    private static void writeCookie(String value, int maxAge) {
        VaadinResponse response = VaadinService.getCurrentResponse();
        if (response == null) {
            return;
        }
        Cookie cookie = new Cookie(UID_COOKIE_NAME, value);
        cookie.setPath("/");
        cookie.setHttpOnly(true);
        cookie.setMaxAge(maxAge);
        response.addCookie(cookie);
    }
}
