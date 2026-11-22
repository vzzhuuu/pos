package com.vince.pos.shared;

import org.springframework.core.MethodParameter;
import org.springframework.http.MediaType;
import org.springframework.http.converter.json.MappingJacksonValue;
import org.springframework.http.server.ServerHttpRequest;
import org.springframework.http.server.ServerHttpResponse;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.servlet.mvc.method.annotation.AbstractMappingJacksonResponseBodyAdvice;

// Runs on every JSON response. Users with the VIEW_COST permission see everything;
// everyone else gets the Public view, which leaves out fields marked @JsonView(Views.Admin.class).
@RestControllerAdvice
public class CostVisibilityAdvice extends AbstractMappingJacksonResponseBodyAdvice {

    @Override
    protected void beforeBodyWriteInternal(MappingJacksonValue bodyContainer, MediaType contentType,
                                           MethodParameter returnType, ServerHttpRequest request,
                                           ServerHttpResponse response) {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        boolean canSeeCost = auth != null && auth.getAuthorities().stream()
                .anyMatch(a -> a.getAuthority().equals("VIEW_COST"));
        bodyContainer.setSerializationView(canSeeCost ? Views.Admin.class : Views.Public.class);
    }
}