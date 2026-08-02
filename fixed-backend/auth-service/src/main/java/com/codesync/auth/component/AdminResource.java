package com.codesync.auth.component;

import com.codesync.auth.dto.AdminLoginDto;
import com.codesync.auth.dto.ApprovalResultDto;
import com.codesync.auth.dto.AdminDashboardDto;
import com.codesync.auth.dto.AdminUserSummaryDto;
import com.codesync.auth.dto.DeveloperAnalyticsDto;
import com.codesync.auth.dto.DeveloperApplicationDto;
import com.codesync.auth.dto.RoleUpdateResponseDto;
import com.codesync.auth.service.implementation.AnalyticsService;
import com.codesync.auth.service.implementation.AdminService;
import com.codesync.auth.service.implementation.DeveloperRoleService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/admin")
@RequiredArgsConstructor
public class AdminResource {

    private final AdminService adminService;
    private final DeveloperRoleService developerRoleService;
    private final AnalyticsService analyticsService;

    /**
     * POST /api/admin/login
     * Body: { username, password }
     * Returns: JWT token string
     */
    @PostMapping("/login")
    public ResponseEntity<Map<String, String>> adminLogin(@Valid @RequestBody AdminLoginDto dto) {
        return ResponseEntity.ok(adminService.loginAdmin(dto));
    }

    /**
     * GET /api/admin/applications
     * Returns list of all pending developer applications (no PDF bytes).
     * Requires valid admin JWT.
     */
    @GetMapping("/applications")
    public ResponseEntity<List<DeveloperApplicationDto>> getPendingApplications() {
        return ResponseEntity.ok(List.of());
    }

    @GetMapping("/users")
    public ResponseEntity<List<AdminUserSummaryDto>> getUsers() {
        return ResponseEntity.ok(adminService.getAllUsers());
    }

    @GetMapping("/developers")
    public ResponseEntity<List<AdminUserSummaryDto>> getActiveDevelopers() {
        return ResponseEntity.ok(adminService.getActiveDevelopers());
    }

    @PutMapping("/users/{userId}/promote")
    public ResponseEntity<RoleUpdateResponseDto> promoteToAdmin(@PathVariable Integer userId) {
        return ResponseEntity.ok(adminService.promoteDeveloperToAdmin(userId));
    }

    @PutMapping("/users/{userId}/demote")
    public ResponseEntity<RoleUpdateResponseDto> demoteToDeveloper(@PathVariable Integer userId) {
        return ResponseEntity.ok(adminService.demoteAdminToDeveloper(userId));
    }

    @PutMapping("/users/{userId}/demote-to-user")
    public ResponseEntity<RoleUpdateResponseDto> demoteToUser(@PathVariable Integer userId) {
        return ResponseEntity.ok(adminService.demoteDeveloperToUser(userId));
    }

    @PutMapping("/users/{userId}/block")
    public ResponseEntity<RoleUpdateResponseDto> toggleBlock(@PathVariable Integer userId) {
        return ResponseEntity.ok(adminService.toggleBlockedStatus(userId));
    }

    @GetMapping("/dashboard")
    public ResponseEntity<AdminDashboardDto> getDashboard() {
        return ResponseEntity.ok(analyticsService.getAdminDashboard());
    }

    @GetMapping("/users/{userId}/analytics")
    public ResponseEntity<DeveloperAnalyticsDto> getUserAnalytics(@PathVariable Integer userId) {
        return ResponseEntity.ok(analyticsService.getDeveloperAnalytics(userId));
    }

    /**
     * POST /api/admin/approve?email=...
     * Approves developer and sends them an email with a registration link.
     */
    @PostMapping("/approve")
    public ResponseEntity<ApprovalResultDto> approveApplication(@RequestParam String email) {
        return ResponseEntity.ok(new ApprovalResultDto(
                "Developer approval flow has been removed. Developers now register directly and sign in without admin approval.",
                null,
                false));
    }

    /**
     * POST /api/admin/reject?email=...
     * Rejects and deletes the developer application.
     */
    @PostMapping("/reject")
    public ResponseEntity<String> rejectApplication(@RequestParam String email) {
        return ResponseEntity.ok("Developer application flow has been removed. There are no approval requests to reject.");
    }
}
