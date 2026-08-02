package com.codesync.collab.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Builder.Default;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class SessionEndedMessage {

    private String sessionId;
    private Integer endedByUserId;
    @Default
    private String eventType = "session_ended";
    @Default
    private String message = "The collaboration session has been ended by the host.";
}
