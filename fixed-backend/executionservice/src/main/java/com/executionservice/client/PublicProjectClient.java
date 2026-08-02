package com.executionservice.client;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatusCode;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;

@Component
public class PublicProjectClient {

    private final RestClient restClient;

    public PublicProjectClient(@Value("${services.project.base-url:http://localhost:8962}") String projectServiceBaseUrl) {
        this.restClient = RestClient.builder()
                .baseUrl(projectServiceBaseUrl)
                .build();
    }

    public boolean isPublicProject(Integer projectId) {
        try {
            restClient.get()
                    .uri("/api/project/public/{id}", projectId)
                    .retrieve()
                    .onStatus(HttpStatusCode::isError, (request, response) -> {
                        throw new RestClientResponseException(
                                "Project is not public",
                                response.getStatusCode().value(),
                                "Project access denied",
                                response.getHeaders(),
                                null,
                                null);
                    })
                    .toBodilessEntity();
            return true;
        } catch (RestClientResponseException ex) {
            return false;
        }
    }
}
