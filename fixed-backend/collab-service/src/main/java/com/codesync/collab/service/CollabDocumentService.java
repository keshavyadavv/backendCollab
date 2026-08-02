package com.codesync.collab.service;

import com.codesync.collab.dto.DocumentStateResponse;
import com.codesync.collab.dto.DocumentSyncMessage;
import com.codesync.collab.dto.EditBatchRequest;
import com.codesync.collab.dto.EditOperationRequest;
import com.codesync.collab.entity.CollabSession;
import com.codesync.collab.feignclient.FileClient;
import com.codesync.collab.repository.CollabRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

@Service
@RequiredArgsConstructor
@Slf4j
public class CollabDocumentService {

    private final Map<String, DocumentState> sessionState = new ConcurrentHashMap<>();
    private final CollabRepository collabRepository;
    private final FileClient fileClient;

    public DocumentStateResponse getDocumentState(String sessionId) {
        CollabSession session = getSessionOrThrow(sessionId);
        DocumentState state = resolveState(session);
        synchronized (state) {
            return DocumentStateResponse.builder()
                    .sessionId(sessionId)
                    .revision(state.revision)
                    .content(state.content)
                    .build();
        }
    }

    public DocumentSyncMessage applyEdit(String sessionId, EditBatchRequest request) {
        CollabSession session = getSessionOrThrow(sessionId);
        if (!"ACTIVE".equalsIgnoreCase(session.getStatus())) {
            throw new RuntimeException("Session has already ended");
        }

        DocumentState state = resolveState(session);
        synchronized (state) {
            Integer userId = request.getUserId();
            int baseRevision = request.getBaseRevision() == null ? state.revision : request.getBaseRevision();

            if (request.getOperations() == null || request.getOperations().isEmpty()) {
                String newContent = request.getContent() == null ? state.content : request.getContent();
                state.content = newContent;
                state.revision += 1;
                state.history = new ArrayList<>();
                persistContent(session, state.content, userId);
                return toMessage(sessionId, state, userId);
            }

            List<EditOperation> transformed = request.getOperations().stream()
                    .map(EditOperation::fromRequest)
                    .toList();

            for (OperationRecord record : state.history) {
                if (record.revision <= baseRevision) {
                    continue;
                }
                transformed = transformed.stream()
                        .map(op -> transform(op, record))
                        .toList();
            }

            List<EditOperation> sortedForApply = transformed.stream()
                    .sorted(Comparator.comparingInt(EditOperation::position))
                    .toList();

            int offsetShift = 0;
            for (EditOperation operation : sortedForApply) {
                EditOperation shifted = operation.shiftedBy(offsetShift);
                String previousContent = state.content;
                state.content = applyOperation(previousContent, shifted);
                state.revision += 1;
                state.history.add(OperationRecord.fromOperation(state.revision, userId, shifted));
                offsetShift += safeText(shifted.insertText).length() - Math.max(0, shifted.deleteCount);
            }

            compactHistory(state);
            persistContent(session, state.content, userId);
            return toMessage(sessionId, state, userId);
        }
    }

    public void clearSessionState(String sessionId) {
        sessionState.remove(sessionId);
    }

    private DocumentState resolveState(CollabSession session) {
        return sessionState.computeIfAbsent(session.getSessionId(), key -> {
            String content = "";
            try {
                String fileContent = fileClient.getFileContent(session.getFileId());
                content = fileContent != null ? fileContent : "";
            } catch (Exception ex) {
                log.warn("Could not preload file content for session {}: {}", session.getSessionId(), ex.getMessage());
            }
            return new DocumentState(content, 0, new ArrayList<>());
        });
    }

    private CollabSession getSessionOrThrow(String sessionId) {
        return collabRepository.findById(sessionId)
                .orElseThrow(() -> new RuntimeException("Session not found with id: " + sessionId));
    }

    private DocumentSyncMessage toMessage(String sessionId, DocumentState state, Integer userId) {
        return DocumentSyncMessage.builder()
                .sessionId(sessionId)
                .revision(state.revision)
                .content(state.content)
                .userId(userId)
                .build();
    }

    private EditOperation transform(EditOperation incoming, OperationRecord prior) {
        EditOperation result = incoming.copy();

        if (prior.deleteCount > 0) {
            int start = result.position;
            int end = start + result.deleteCount;
            int pStart = prior.position;
            int pEnd = prior.position + prior.deleteCount;

            if (pEnd <= start) {
                result.position = Math.max(0, result.position - prior.deleteCount);
            } else if (pStart < end && pEnd > start) {
                int removedBeforeStart = Math.max(0, Math.min(prior.deleteCount, start - pStart));
                result.position = Math.max(0, result.position - removedBeforeStart);
                int overlap = Math.max(0, Math.min(end, pEnd) - Math.max(start, pStart));
                result.deleteCount = Math.max(0, result.deleteCount - overlap);
            }
        }

        int insertLen = safeText(prior.insertText).length();
        if (insertLen > 0) {
            if (prior.position <= result.position) {
                result.position += insertLen;
            } else if (prior.position < result.position + result.deleteCount) {
                result.deleteCount += insertLen;
            }
        }

        return result;
    }

    private String applyOperation(String content, EditOperation operation) {
        String safeContent = content == null ? "" : content;
        int contentLength = safeContent.length();
        int position = Math.max(0, Math.min(operation.position, contentLength));
        int deleteCount = Math.max(0, operation.deleteCount);
        int end = Math.min(contentLength, position + deleteCount);
        String insertText = safeText(operation.insertText);
        return safeContent.substring(0, position) + insertText + safeContent.substring(end);
    }

    private void compactHistory(DocumentState state) {
        int maxHistory = 2000;
        if (state.history.size() <= maxHistory) {
            return;
        }
        int trimTo = state.history.size() - maxHistory;
        state.history = new ArrayList<>(state.history.subList(trimTo, state.history.size()));
    }

    private void persistContent(CollabSession session, String content, Integer actorUserId) {
        if (session.getFileId() == null) {
            return;
        }
        Integer effectiveUserId = actorUserId != null ? actorUserId : session.getOwnerId();
        if (effectiveUserId == null) {
            return;
        }
        try {
            Map<String, Object> request = new HashMap<>();
            request.put("content", safeText(content));
            request.put("userId", effectiveUserId);
            fileClient.updateFileContent(session.getFileId(), request);
        } catch (Exception ex) {
            log.warn("Could not persist collaborative content for session {}: {}", session.getSessionId(), ex.getMessage());
        }
    }

    private String safeText(String value) {
        return value == null ? "" : value;
    }

    private static final class DocumentState {
        private String content;
        private int revision;
        private List<OperationRecord> history;

        private DocumentState(String content, int revision, List<OperationRecord> history) {
            this.content = content;
            this.revision = revision;
            this.history = history;
        }
    }

    private static final class OperationRecord {
        private final int revision;
        private final Integer userId;
        private final int position;
        private final int deleteCount;
        private final String insertText;

        private OperationRecord(int revision, Integer userId, int position, int deleteCount, String insertText) {
            this.revision = revision;
            this.userId = userId;
            this.position = position;
            this.deleteCount = deleteCount;
            this.insertText = insertText == null ? "" : insertText;
        }

        private static OperationRecord fromOperation(int revision, Integer userId, EditOperation operation) {
            return new OperationRecord(revision, userId, operation.position, operation.deleteCount, operation.insertText);
        }

    }

    private static final class EditOperation {
        private int position;
        private int deleteCount;
        private String insertText;

        private EditOperation(int position, int deleteCount, String insertText) {
            this.position = Math.max(0, position);
            this.deleteCount = Math.max(0, deleteCount);
            this.insertText = insertText == null ? "" : insertText;
        }

        private static EditOperation fromRequest(EditOperationRequest request) {
            if (request == null) {
                return new EditOperation(0, 0, "");
            }
            return new EditOperation(
                    request.getPosition() == null ? 0 : request.getPosition(),
                    request.getDeleteCount() == null ? 0 : request.getDeleteCount(),
                    request.getInsertText()
            );
        }

        private EditOperation shiftedBy(int delta) {
            return new EditOperation(Math.max(0, this.position + delta), this.deleteCount, this.insertText);
        }

        private EditOperation copy() {
            return new EditOperation(position, deleteCount, insertText);
        }

        private int position() {
            return position;
        }
    }
}
