package com.sourcecode.exam.auth_service.security;

import com.sourcecode.exam.auth_service.exception.ApiException;
import com.sourcecode.exam.auth_service.exception.ErrorCode;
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

    public SessionService(StringRedisTemplate redis,
                          @Value("${app.session.idle-timeout-seconds}") long idleSeconds) {
        this.redis = redis;
        this.idleTimeout = Duration.ofSeconds(idleSeconds);
    }

    /** Creates the user's one session, or refuses if one is already active. */
    public String start(UUID userId) {
        String key = "session:" + userId;
        String sid = UUID.randomUUID().toString();

        // Atomic "set if absent, with expiry": two simultaneous logins cannot both succeed
        Boolean created = redis.opsForValue().setIfAbsent(key, sid, idleTimeout);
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
