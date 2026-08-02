package com.codesync.collab.component;

import feign.RequestInterceptor;
import feign.RequestTemplate;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;

@Component
@Slf4j
public class FeignAuthInterceptor implements RequestInterceptor {

    @Override
    public void apply(RequestTemplate template) {

        Authentication authentication =
                SecurityContextHolder.getContext().getAuthentication();
                                                                                             
        if (authentication != null && authentication.getCredentials() instanceof String token
                && !token.isBlank()) {

            // Send JWT to auth-service
            template.header("Authorization", token);
            log.debug("Forwarding authorization token to downstream service");
            return;
        }
        log.debug("No authorization token available for downstream request");
    }
}
