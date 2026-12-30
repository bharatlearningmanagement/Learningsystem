package com.lms.exam.auth.security;

import com.lms.exam.auth.exception.ApiException;
import com.lms.exam.auth.exception.ErrorCode;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.util.UUID;

@Service
public class SessionService {

    private static final DefaultRedisScript<Long> DELETE_IF_SESSION_MATCHES =
            new DefaultRedisScript<>(
                    "if redis.call('get', KEYS[1]) == ARGV[1] then "
                            + "return redis.call('del', KEYS[1]) else return 0 end",
                    Long.class);

    private final StringRedisTemplate redis;
    private final Duration idleTimeout;
    private final Duration rememberMeTimeout;

    public SessionService(StringRedisTemplate redis,
                          @Value("${app.session.idle-timeout-seconds}") long idleSeconds,
                          @Value("${app.session.remember-me-seconds}") long rememberMeSeconds) {
        this.redis = redis;
        this.idleTimeout = Duration.ofSeconds(idleSeconds);
        this.rememberMeTimeout = Duration.ofSeconds(rememberMeSeconds);
    }

    /** Creates the user's one session, or refuses if one is already active. */
    public String start(UUID userId) {
        return start(userId, false);
    }

    public String start(UUID userId, boolean rememberMe) {
        String key = "session:" + userId;
        String sid = UUID.randomUUID().toString();
        Duration ttl = rememberMe ? rememberMeTimeout : idleTimeout;

        // Atomic "set if absent, with expiry": two simultaneous logins cannot both succeed
        Boolean created = redis.opsForValue().setIfAbsent(key, sid, ttl);
        if (!Boolean.TRUE.equals(created)) {
            Long secondsLeft = redis.getExpire(key);
            long minutes = (secondsLeft == null || secondsLeft < 0) ? 1 : Math.max(1, (secondsLeft + 59) / 60);
            throw new ApiException(HttpStatus.CONFLICT, ErrorCode.ALREADY_LOGGED_IN,
                    "This account already has an active session. Log out from the other browser or device, "
                  + "then sign in again. If that browser was closed without logging out, "
                  + "you can sign in again in about " + minutes + " minute(s).");
        }
        return sid;
    }

    public boolean end(UUID userId, String sid) {
        Long deleted = redis.execute(
                DELETE_IF_SESSION_MATCHES, java.util.List.of("session:" + userId), sid);
        return deleted != null && deleted == 1;
    }

    public boolean isCurrent(UUID userId, String sid) {
        return sid.equals(redis.opsForValue().get("session:" + userId));
    }
}
