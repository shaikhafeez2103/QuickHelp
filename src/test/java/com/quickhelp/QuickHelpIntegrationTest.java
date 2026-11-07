package com.quickhelp;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.quickhelp.dto.*;
import com.quickhelp.entity.User;
import com.quickhelp.repository.UserRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.MethodOrderer;
import org.junit.jupiter.api.Order;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestMethodOrder;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("h2")
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
public class QuickHelpIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    private String loginAndGetToken(String email, String password) throws Exception {
        LoginRequest req = new LoginRequest();
        req.setEmail(email);
        req.setPassword(password);

        MvcResult result = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isOk())
                .andReturn();

        JsonNode json = objectMapper.readTree(result.getResponse().getContentAsString());
        return json.get("token").asText();
    }

    @Test
    @Order(1)
    @DisplayName("1. Registration, BCrypt Password Hashing, Duplicate Email, and Admin Spoofing Prevention")
    void testRegistrationAndPasswordHashingAndAdminPrevention() throws Exception {
        RegisterRequest citizenReq = new RegisterRequest();
        citizenReq.setFullName("Smt. Savitri Devi");
        citizenReq.setEmail("savitri.devi@quickhelp.in");
        citizenReq.setPhone("+91 9876543210");
        citizenReq.setPassword("Savitri@123");
        citizenReq.setRole("CITIZEN");
        citizenReq.setAddress("Karol Bagh, New Delhi");

        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(citizenReq)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.token").isNotEmpty())
                .andExpect(jsonPath("$.user.role").value("CITIZEN"));

        // Duplicate email registration -> 409 Conflict
        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(citizenReq)))
                .andExpect(status().isConflict());

        // Verify BCrypt password hashing in database (never plaintext, never exposed in JSON)
        User savedUser = userRepository.findByEmailIgnoreCase("savitri.devi@quickhelp.in").orElseThrow();
        assertThat(savedUser.getPasswordHash()).isNotEqualTo("Savitri@123");
        assertThat(savedUser.getPasswordHash()).startsWith("$2a$");
        assertThat(passwordEncoder.matches("Savitri@123", savedUser.getPasswordHash())).isTrue();

        // Security check: Public registration as ADMIN must be rejected with 403 Forbidden
        RegisterRequest hackerAdminReq = new RegisterRequest();
        hackerAdminReq.setFullName("Fake Admin");
        hackerAdminReq.setEmail("fake.admin@quickhelp.in");
        hackerAdminReq.setPhone("+91 9999999999");
        hackerAdminReq.setPassword("Hacker@123");
        hackerAdminReq.setRole("ADMIN");

        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(hackerAdminReq)))
                .andExpect(status().isForbidden());
    }

    @Test
    @Order(2)
    @DisplayName("2. Login, Invalid Credentials, Tampered JWT Rejection, and Input Validation")
    void testLoginAndInvalidCredentialsAndJwtSecurity() throws Exception {
        String token = loginAndGetToken("ramesh.sharma@quickhelp.in", "Citizen@123");
        assertThat(token).isNotBlank();

        // Invalid Password -> 401 Unauthorized
        LoginRequest badPwd = new LoginRequest();
        badPwd.setEmail("ramesh.sharma@quickhelp.in");
        badPwd.setPassword("WrongPassword999");
        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(badPwd)))
                .andExpect(status().isUnauthorized());

        // Tampered JWT signature -> 401 Unauthorized
        String tamperedToken = token.substring(0, token.length() - 4) + "XXXX";
        mockMvc.perform(get("/api/auth/profile")
                        .header("Authorization", "Bearer " + tamperedToken))
                .andExpect(status().isUnauthorized());

        // Malformed JWT -> 401 Unauthorized
        mockMvc.perform(get("/api/auth/profile")
                        .header("Authorization", "Bearer not-a-valid-jwt-token"))
                .andExpect(status().isUnauthorized());

        // Input validation failure -> 400 Bad Request
        RegisterRequest invalidReg = new RegisterRequest();
        invalidReg.setFullName("");
        invalidReg.setEmail("not-an-email");
        invalidReg.setPhone("abc");
        invalidReg.setPassword("123");
        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(invalidReg)))
                .andExpect(status().isBadRequest());
    }

    @Test
    @Order(3)
    @DisplayName("3. Strict Role-Based Access Control Across Citizen, Assistant, and Admin Endpoints")
    void testRoleAuthorizationAndCrossRoleProtection() throws Exception {
        String citizenToken = loginAndGetToken("ramesh.sharma@quickhelp.in", "Citizen@123");
        String assistantToken = loginAndGetToken("ananya.verma@quickhelp.in", "Assistant@123");
        String adminToken = loginAndGetToken("admin@quickhelp.in", "Admin@123");

        // Unauthenticated user cannot access admin dashboard -> 401
        mockMvc.perform(get("/api/admin/dashboard"))
                .andExpect(status().isUnauthorized());

        // Citizen cannot access admin dashboard -> 403 Forbidden
        mockMvc.perform(get("/api/admin/dashboard")
                        .header("Authorization", "Bearer " + citizenToken))
                .andExpect(status().isForbidden());

        // Assistant cannot access admin dashboard -> 403 Forbidden
        mockMvc.perform(get("/api/admin/dashboard")
                        .header("Authorization", "Bearer " + assistantToken))
                .andExpect(status().isForbidden());

        // Citizen cannot access Assistant booking queue -> 403 Forbidden
        mockMvc.perform(get("/api/bookings/assistant")
                        .header("Authorization", "Bearer " + citizenToken))
                .andExpect(status().isForbidden());

        // Assistant cannot access Citizen booking list or create a citizen booking -> 403 Forbidden
        mockMvc.perform(get("/api/bookings/citizen")
                        .header("Authorization", "Bearer " + assistantToken))
                .andExpect(status().isForbidden());

        CreateBookingRequest asstBookAttempt = new CreateBookingRequest();
        asstBookAttempt.setServiceCategoryId(1L);
        asstBookAttempt.setServiceDescription("Assistant trying to create citizen booking");
        asstBookAttempt.setBookingDate(LocalDate.now().plusDays(4).toString());
        asstBookAttempt.setBookingTime("10:00");
        asstBookAttempt.setDurationHours(1);
        asstBookAttempt.setLocation("Office");

        mockMvc.perform(post("/api/bookings")
                        .header("Authorization", "Bearer " + assistantToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(asstBookAttempt)))
                .andExpect(status().isForbidden());

        // Admin can access admin dashboard -> 200 OK
        mockMvc.perform(get("/api/admin/dashboard")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalCitizens").isNumber())
                .andExpect(jsonPath("$.totalBookings").isNumber());
    }

    @Test
    @Order(4)
    @DisplayName("4. Unapproved Assistant Restriction & Admin Assistant Approval/Rejection Workflow")
    void testAssistantApprovalAndUnapprovedRestriction() throws Exception {
        String citizenToken = loginAndGetToken("ramesh.sharma@quickhelp.in", "Citizen@123");
        String pendingAssistantToken = loginAndGetToken("priya.nair@quickhelp.in", "Assistant@123");
        String adminToken = loginAndGetToken("admin@quickhelp.in", "Admin@123");

        // Create an open booking as Citizen
        CreateBookingRequest bookReq = new CreateBookingRequest();
        bookReq.setServiceCategoryId(1L);
        bookReq.setSubService("Certificate application assistance");
        bookReq.setServiceDescription("Need help with senior citizen income certificate form.");
        bookReq.setBookingDate(LocalDate.now().plusDays(5).toString());
        bookReq.setBookingTime("10:00");
        bookReq.setDurationHours(2);
        bookReq.setLocation("Tehsil Office Counter 3, New Delhi");

        MvcResult createdRes = mockMvc.perform(post("/api/bookings")
                        .header("Authorization", "Bearer " + citizenToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(bookReq)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.totalAmount").value(120.00))
                .andReturn();

        Long bookingId = objectMapper.readTree(createdRes.getResponse().getContentAsString()).get("id").asLong();

        // Unapproved (PENDING) assistant Priya tries to accept booking -> 403 Forbidden
        mockMvc.perform(put("/api/bookings/" + bookingId + "/accept")
                        .header("Authorization", "Bearer " + pendingAssistantToken))
                .andExpect(status().isForbidden());

        // Priya updates her availability and application details
        mockMvc.perform(put("/api/assistants/availability")
                        .header("Authorization", "Bearer " + pendingAssistantToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"available\":true,\"availability\":\"Mon-Sat, 8:00 AM - 6:00 PM\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.available").value(true));

        // Admin approves Priya's assistant application
        MvcResult statusRes = mockMvc.perform(get("/api/assistants/application-status")
                        .header("Authorization", "Bearer " + pendingAssistantToken))
                .andExpect(status().isOk())
                .andReturn();
        Long priyaProfileId = objectMapper.readTree(statusRes.getResponse().getContentAsString()).get("id").asLong();

        mockMvc.perform(put("/api/admin/assistants/" + priyaProfileId + "/approve")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"remarks\":\"Approved in integration test\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.verificationStatus").value("APPROVED"));

        // Now approved Priya can accept the booking -> 200 OK
        mockMvc.perform(put("/api/bookings/" + bookingId + "/accept")
                        .header("Authorization", "Bearer " + pendingAssistantToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ACCEPTED"));
    }

    @Test
    @Order(5)
    @DisplayName("5. Complete Booking Lifecycle, Payment Calculation, Double Booking & Conflict Prevention, and Review Restrictions")
    void testBookingLifecycleDoubleBookingAndReviews() throws Exception {
        String citizen1Token = loginAndGetToken("ramesh.sharma@quickhelp.in", "Citizen@123");
        String citizen2Token = loginAndGetToken("kamala.devi@quickhelp.in", "Citizen@123");
        String assistantToken = loginAndGetToken("ananya.verma@quickhelp.in", "Assistant@123");
        String adminToken = loginAndGetToken("admin@quickhelp.in", "Admin@123");

        String targetDate = LocalDate.now().plusDays(6).toString();

        // Past date validation -> 400 Bad Request
        CreateBookingRequest pastReq = new CreateBookingRequest();
        pastReq.setServiceCategoryId(3L);
        pastReq.setServiceDescription("Past date booking attempt");
        pastReq.setBookingDate("2020-01-01");
        pastReq.setBookingTime("11:00");
        pastReq.setDurationHours(2);
        pastReq.setLocation("SBI Main Branch");

        mockMvc.perform(post("/api/bookings")
                        .header("Authorization", "Bearer " + citizen1Token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(pastReq)))
                .andExpect(status().isBadRequest());

        // Citizen 1 creates a 3-hour booking (3 × ₹60 = ₹180)
        CreateBookingRequest req1 = new CreateBookingRequest();
        req1.setServiceCategoryId(3L); // Banking Assistance
        req1.setSubService("Bank form assistance");
        req1.setServiceDescription("Help with pension account KYC form.");
        req1.setBookingDate(targetDate);
        req1.setBookingTime("11:00");
        req1.setDurationHours(3);
        req1.setLocation("SBI Main Branch, New Delhi");

        MvcResult res1 = mockMvc.perform(post("/api/bookings")
                        .header("Authorization", "Bearer " + citizen1Token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req1)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.hourlyRate").value(60.00))
                .andExpect(jsonPath("$.totalAmount").value(180.00))
                .andExpect(jsonPath("$.status").value("PENDING"))
                .andReturn();

        Long booking1Id = objectMapper.readTree(res1.getResponse().getContentAsString()).get("id").asLong();

        // Double booking prevention: Citizen 1 tries to book overlapping slot (12:00 - 14:00) on same date -> 409 Conflict
        CreateBookingRequest overlapReq = new CreateBookingRequest();
        overlapReq.setServiceCategoryId(1L);
        overlapReq.setServiceDescription("Overlapping booking attempt");
        overlapReq.setBookingDate(targetDate);
        overlapReq.setBookingTime("12:00");
        overlapReq.setDurationHours(2);
        overlapReq.setLocation("Collectorate");

        mockMvc.perform(post("/api/bookings")
                        .header("Authorization", "Bearer " + citizen1Token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(overlapReq)))
                .andExpect(status().isConflict());

        // IDOR Protection: Citizen 2 tries to view or cancel Citizen 1's booking -> 403 Forbidden
        mockMvc.perform(get("/api/bookings/" + booking1Id)
                        .header("Authorization", "Bearer " + citizen2Token))
                .andExpect(status().isForbidden());

        mockMvc.perform(put("/api/bookings/" + booking1Id + "/cancel")
                        .header("Authorization", "Bearer " + citizen2Token))
                .andExpect(status().isForbidden());

        // Invalid state transition: Assistant tries to COMPLETE booking before accepting/starting -> 400/403
        mockMvc.perform(put("/api/bookings/" + booking1Id + "/complete")
                        .header("Authorization", "Bearer " + assistantToken))
                .andExpect(status().is4xxClientError());

        // Review restriction: Citizen 1 tries to review booking before it is COMPLETED -> 400 Bad Request
        ReviewRequest prematureReview = new ReviewRequest();
        prematureReview.setBookingId(booking1Id);
        prematureReview.setRating(5);
        prematureReview.setFeedback("Trying to review early");

        mockMvc.perform(post("/api/reviews")
                        .header("Authorization", "Bearer " + citizen1Token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(prematureReview)))
                .andExpect(status().isBadRequest());

        // Assistant accepts booking -> ACCEPTED
        mockMvc.perform(put("/api/bookings/" + booking1Id + "/accept")
                        .header("Authorization", "Bearer " + assistantToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ACCEPTED"));

        // Assistant conflict prevention: Citizen 2 creates booking on same date/time (11:30), Assistant Ananya tries to accept -> 409 Conflict
        CreateBookingRequest c2Req = new CreateBookingRequest();
        c2Req.setServiceCategoryId(2L);
        c2Req.setServiceDescription("Railway platform guidance");
        c2Req.setBookingDate(targetDate);
        c2Req.setBookingTime("11:30");
        c2Req.setDurationHours(2);
        c2Req.setLocation("New Delhi Station");

        MvcResult c2Res = mockMvc.perform(post("/api/bookings")
                        .header("Authorization", "Bearer " + citizen2Token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(c2Req)))
                .andExpect(status().isCreated())
                .andReturn();
        Long conflictingBookingId = objectMapper.readTree(c2Res.getResponse().getContentAsString()).get("id").asLong();

        mockMvc.perform(put("/api/bookings/" + conflictingBookingId + "/accept")
                        .header("Authorization", "Bearer " + assistantToken))
                .andExpect(status().isConflict());

        // Assistant starts service -> IN_PROGRESS, then completes service -> COMPLETED
        mockMvc.perform(put("/api/bookings/" + booking1Id + "/start")
                        .header("Authorization", "Bearer " + assistantToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("IN_PROGRESS"));

        // Cannot cancel once IN_PROGRESS -> 400 Bad Request
        mockMvc.perform(put("/api/bookings/" + booking1Id + "/cancel")
                        .header("Authorization", "Bearer " + citizen1Token))
                .andExpect(status().isBadRequest());

        mockMvc.perform(put("/api/bookings/" + booking1Id + "/complete")
                        .header("Authorization", "Bearer " + assistantToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("COMPLETED"))
                .andExpect(jsonPath("$.paymentStatus").value("PAID"));

        // Citizen 1 submits valid review (flagged as complaint to test complaint resolution) on COMPLETED booking -> 201 Created
        ReviewRequest validReview = new ReviewRequest();
        validReview.setBookingId(booking1Id);
        validReview.setRating(4);
        validReview.setFeedback("Good banking form guidance, minor delay at counter.");
        validReview.setComplaint(true);

        MvcResult revRes = mockMvc.perform(post("/api/reviews")
                        .header("Authorization", "Bearer " + citizen1Token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(validReview)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.rating").value(4))
                .andExpect(jsonPath("$.complaintStatus").value("OPEN"))
                .andReturn();
        Long reviewId = objectMapper.readTree(revRes.getResponse().getContentAsString()).get("id").asLong();

        // Duplicate review prevention -> 409 Conflict
        mockMvc.perform(post("/api/reviews")
                        .header("Authorization", "Bearer " + citizen1Token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(validReview)))
                .andExpect(status().isConflict());

        // Admin resolves the complaint -> 200 OK
        mockMvc.perform(put("/api/admin/complaints/" + reviewId + "/resolve")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"adminResponse\":\"Checked and resolved by Admin.\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.complaintStatus").value("RESOLVED"));
    }

    @Test
    @Order(6)
    @DisplayName("6. Assistant Rejection, Booking Cancellation, Payment Security, and File Upload Security")
    void testRejectionCancellationPaymentAndFileSecurity() throws Exception {
        String citizenToken = loginAndGetToken("kamala.devi@quickhelp.in", "Citizen@123");
        String assistantToken = loginAndGetToken("vikram.singh@quickhelp.in", "Assistant@123");

        // Create booking for rejection test
        CreateBookingRequest req = new CreateBookingRequest();
        req.setServiceCategoryId(4L);
        req.setServiceDescription("Need help uploading certificate");
        req.setBookingDate(LocalDate.now().plusDays(8).toString());
        req.setBookingTime("15:00");
        req.setDurationHours(1);
        req.setLocation("Community Center");

        MvcResult res = mockMvc.perform(post("/api/bookings")
                        .header("Authorization", "Bearer " + citizenToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isCreated())
                .andReturn();
        Long rejectBookingId = objectMapper.readTree(res.getResponse().getContentAsString()).get("id").asLong();

        // Assistant rejects booking -> REJECTED
        mockMvc.perform(put("/api/bookings/" + rejectBookingId + "/reject")
                        .header("Authorization", "Bearer " + assistantToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"Out of station\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("REJECTED"));

        // Payment security: Cannot mark payment PAID on a REJECTED booking -> 400 Bad Request
        mockMvc.perform(post("/api/payments/booking/" + rejectBookingId)
                        .header("Authorization", "Bearer " + citizenToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"paymentMethod\":\"CASH_AFTER_SERVICE\",\"status\":\"PAID\"}"))
                .andExpect(status().isBadRequest());

        // Payment security: Citizen cannot self-refund -> 403 Forbidden
        mockMvc.perform(post("/api/payments/booking/" + rejectBookingId)
                        .header("Authorization", "Bearer " + citizenToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"paymentMethod\":\"CASH_AFTER_SERVICE\",\"status\":\"REFUNDED\"}"))
                .andExpect(status().isForbidden());

        // Create another booking and cancel it as Citizen -> CANCELLED
        req.setBookingTime("17:00");
        MvcResult resCancel = mockMvc.perform(post("/api/bookings")
                        .header("Authorization", "Bearer " + citizenToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isCreated())
                .andReturn();
        Long cancelBookingId = objectMapper.readTree(resCancel.getResponse().getContentAsString()).get("id").asLong();

        mockMvc.perform(put("/api/bookings/" + cancelBookingId + "/cancel")
                        .header("Authorization", "Bearer " + citizenToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"No longer needed\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CANCELLED"));

        // File Upload Security Test 1: Reject malicious executable (.exe)
        MockMultipartFile maliciousExe = new MockMultipartFile(
                "file", "malware.exe", "application/x-msdownload", "MZ-fake-executable".getBytes());

        mockMvc.perform(multipart("/api/files/upload-photo")
                        .file(maliciousExe)
                        .header("Authorization", "Bearer " + citizenToken))
                .andExpect(status().isBadRequest());

        // File Upload Security Test 2: Reject MIME-spoofed .png containing HTML/script payload
        MockMultipartFile spoofedPng = new MockMultipartFile(
                "file", "fake-image.png", "image/png", "<html><script>alert('xss')</script></html>".getBytes());

        mockMvc.perform(multipart("/api/files/upload-photo")
                        .file(spoofedPng)
                        .header("Authorization", "Bearer " + citizenToken))
                .andExpect(status().isBadRequest());

        // File Upload Security Test 3: Valid PNG magic bytes upload succeeds (200 OK)
        byte[] validPngBytes = new byte[] {
                (byte)0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A,
                0x00, 0x00, 0x00, 0x0D, 0x49, 0x48, 0x44, 0x52,
                0x00, 0x00, 0x00, 0x01, 0x00, 0x00, 0x00, 0x01,
                0x08, 0x06, 0x00, 0x00, 0x00, 0x1F, 0x15, (byte)0xC4, (byte)0x89
        };
        MockMultipartFile validPng = new MockMultipartFile(
                "file", "avatar.png", "image/png", validPngBytes);

        mockMvc.perform(multipart("/api/files/upload-photo")
                        .file(validPng)
                        .header("Authorization", "Bearer " + citizenToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.url").isNotEmpty());
    }

    @Test
    @Order(7)
    @DisplayName("7. User Suspension Enforcement, Profile & Password Update, Service Management, Notifications & Frontend Assets")
    void testUserSuspensionProfileNotificationsAndFrontendAssets() throws Exception {
        String savitriToken = loginAndGetToken("savitri.devi@quickhelp.in", "Savitri@123");
        String rameshToken = loginAndGetToken("ramesh.sharma@quickhelp.in", "Citizen@123");
        String adminToken = loginAndGetToken("admin@quickhelp.in", "Admin@123");

        // 7a. Profile Update & Password Change
        UpdateProfileRequest profReq = new UpdateProfileRequest();
        profReq.setFullName("Smt. Savitri Devi Updated");
        profReq.setPhone("+91 9876543211");
        profReq.setAddress("Updated Address, Karol Bagh");
        profReq.setAge(71);

        mockMvc.perform(put("/api/auth/profile")
                        .header("Authorization", "Bearer " + savitriToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(profReq)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.fullName").value("Smt. Savitri Devi Updated"));

        ChangePasswordRequest pwdReq = new ChangePasswordRequest();
        pwdReq.setCurrentPassword("Savitri@123");
        pwdReq.setNewPassword("SavitriNew@456");

        mockMvc.perform(put("/api/auth/change-password")
                        .header("Authorization", "Bearer " + savitriToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(pwdReq)))
                .andExpect(status().isOk());

        // 7b. Admin suspends Savitri -> her existing JWT token is immediately blocked (401) and login returns 403
        User savitri = userRepository.findByEmailIgnoreCase("savitri.devi@quickhelp.in").orElseThrow();
        mockMvc.perform(put("/api/admin/users/" + savitri.getId() + "/suspend")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"suspended\":true}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.suspended").value(true));

        mockMvc.perform(get("/api/auth/profile")
                        .header("Authorization", "Bearer " + savitriToken))
                .andExpect(status().isUnauthorized());

        LoginRequest suspendedLogin = new LoginRequest();
        suspendedLogin.setEmail("savitri.devi@quickhelp.in");
        suspendedLogin.setPassword("SavitriNew@456");
        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(suspendedLogin)))
                .andExpect(status().isForbidden());

        // Reactivate Savitri
        mockMvc.perform(put("/api/admin/users/" + savitri.getId() + "/suspend")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"suspended\":false}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.suspended").value(false));

        // 7c. Verify Frontend HTML, CSS, JS assets and key DOM elements
        String indexHtml = mockMvc.perform(get("/index.html"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        assertThat(indexHtml).contains("Helping You Access Public Services, Easily.");
        assertThat(indexHtml).contains("view-landing", "view-login", "view-register", "view-dashboard");

        String stylesCss = mockMvc.perform(get("/css/styles.css"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        assertThat(stylesCss).contains("#123B66", "#2563EB", "#0D9488", "#F5F8FC");

        String appJs = mockMvc.perform(get("/js/app.js"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        assertThat(appJs).contains("renderBookingWizard", "openBookingDetailsModal", "renderAdminTab");

        // 7d. Verify Public Services, Notifications, Payments, and Activity Logs
        mockMvc.perform(get("/api/services"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(5));

        mockMvc.perform(get("/api/notifications")
                        .header("Authorization", "Bearer " + rameshToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.notifications").isArray());

        mockMvc.perform(put("/api/notifications/read-all")
                        .header("Authorization", "Bearer " + rameshToken))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/payments/booking/1")
                        .header("Authorization", "Bearer " + rameshToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("PAID"));

        mockMvc.perform(get("/api/admin/activity-logs")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$").isArray());
    }
}
