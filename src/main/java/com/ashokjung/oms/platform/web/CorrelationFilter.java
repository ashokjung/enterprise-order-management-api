package com.ashokjung.oms.platform.web;

import com.ashokjung.oms.shared.messaging.CorrelationContext;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.UUID;
import java.util.regex.Pattern;
import org.slf4j.MDC;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

/** Takes X-Correlation-Id from the caller, or creates one, and passes it to logs, messages and the response. */
@Component
@org.springframework.core.annotation.Order(org.springframework.core.Ordered.HIGHEST_PRECEDENCE)
public class CorrelationFilter extends OncePerRequestFilter {

    public static final String HEADER = "X-Correlation-Id";
    private static final Pattern SAFE = Pattern.compile("[A-Za-z0-9._-]{8,64}");

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String id = safeId(request.getHeader(HEADER));
        response.setHeader(HEADER, id);
        MDC.put("correlationId", id);
        Failure failure = new Failure();
        try {
            CorrelationContext.runWith(id, null, () -> failure.capture(() -> chain.doFilter(request, response)));
        } finally {
            MDC.remove("correlationId");
        }
        failure.rethrow();
    }

    /** Only a value that cannot break a header or a log line is taken over. */
    private static String safeId(String supplied) {
        return supplied != null && SAFE.matcher(supplied).matches() ? supplied : UUID.randomUUID().toString();
    }

    @FunctionalInterface
    private interface ServletWork {
        void run() throws ServletException, IOException;
    }

    /** Carries checked exceptions out of the Runnable unchanged. */
    private static final class Failure {

        private ServletException servlet;
        private IOException io;

        void capture(ServletWork work) {
            try {
                work.run();
            } catch (ServletException e) {
                servlet = e;
            } catch (IOException e) {
                io = e;
            }
        }

        void rethrow() throws ServletException, IOException {
            if (servlet != null) {
                throw servlet;
            }
            if (io != null) {
                throw io;
            }
        }
    }
}
