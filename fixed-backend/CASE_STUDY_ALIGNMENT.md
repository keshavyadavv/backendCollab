# CodeSync Case Study Alignment

This backend already covered these service boundaries from the PDF:

- `auth-service`
- `project-service`
- `editor-service`
- `collab-service`
- `versionservice`
- `executionservice`
- `api-gateway`
- `serviceregistry`

The PDF also requires two backend services that were missing from the repo:

- `comment-service`
- `notification-service`

This update adds both of those Spring Boot microservices and wires them into the gateway.

## Added comment-service

Implements the PDF's "Comment / Code-Review-Service" baseline:

- add inline comment
- reply to comment
- resolve / unresolve comment
- edit comment
- soft delete comment
- list project comments
- list file comments

Core classes:

- `CodeReviewComment`
- `CodeReviewCommentRepository`
- `CodeReviewCommentService`
- `CodeReviewCommentServiceImpl`
- `CommentResource`

## Added notification-service

Implements the PDF's "Notification-Service" baseline:

- create direct notification
- broadcast notification
- list notifications by recipient
- unread count
- mark one read
- mark all read

Core classes:

- `Notification`
- `NotificationRepository`
- `NotificationService`
- `NotificationServiceImpl`
- `NotificationResource`

## Gateway routing

Added routes for:

- `/api/comments/**` -> `comment-service` on `8087`
- `/api/notifications/**` -> `notification-service` on `8088`

## New alignment work in existing services

### auth-service

Added user lookup endpoints so the collaboration services can behave more like the case study:

- lookup user id by email
- search users by username

### project-service

Extended the project domain beyond simple owner CRUD:

- owner is automatically added as a project member
- project members are stored explicitly
- project invites are stored explicitly
- invite member by username/email
- accept/decline invite
- list project members
- list projects by membership
- remove non-owner members
- send a notification when an invite is created

## Still not fully aligned with the PDF

The PDF describes more than just service names. These larger features still need phased implementation:

- kick participant and active session lookup in `collab-service`
- OT/CRDT real-time merge strategy
- execution queue via RabbitMQ
- execution status model `QUEUED -> RUNNING -> COMPLETED / FAILED / TIMED_OUT / CANCELLED`
- real-time stdout streaming over WebSocket
- supported language registry with runtime/image management
- proper Myers diff implementation in `versionservice`
- admin analytics and audit log services
- Spring MVC website controller layer mentioned by the PDF

This commit moves the backend architecture much closer to the case study by matching the missing microservice boundaries first.
