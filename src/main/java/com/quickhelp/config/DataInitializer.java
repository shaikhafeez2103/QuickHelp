package com.quickhelp.config;

import com.quickhelp.entity.*;
import com.quickhelp.repository.*;
import com.quickhelp.service.ActivityLogService;
import com.quickhelp.service.NotificationService;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.CommandLineRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;

@Component
public class DataInitializer implements CommandLineRunner {

    private final UserRepository userRepository;
    private final CitizenProfileRepository citizenProfileRepository;
    private final AssistantProfileRepository assistantProfileRepository;
    private final ServiceCategoryRepository serviceCategoryRepository;
    private final BookingRepository bookingRepository;
    private final PaymentRepository paymentRepository;
    private final ReviewRepository reviewRepository;
    private final PasswordEncoder passwordEncoder;
    private final NotificationService notificationService;
    private final ActivityLogService activityLogService;

    @Value("${app.admin.email:admin@quickhelp.in}")
    private String adminEmail;

    @Value("${app.admin.password:Admin@123}")
    private String adminPassword;

    public DataInitializer(
            UserRepository userRepository,
            CitizenProfileRepository citizenProfileRepository,
            AssistantProfileRepository assistantProfileRepository,
            ServiceCategoryRepository serviceCategoryRepository,
            BookingRepository bookingRepository,
            PaymentRepository paymentRepository,
            ReviewRepository reviewRepository,
            PasswordEncoder passwordEncoder,
            NotificationService notificationService,
            ActivityLogService activityLogService) {
        this.userRepository = userRepository;
        this.citizenProfileRepository = citizenProfileRepository;
        this.assistantProfileRepository = assistantProfileRepository;
        this.serviceCategoryRepository = serviceCategoryRepository;
        this.bookingRepository = bookingRepository;
        this.paymentRepository = paymentRepository;
        this.reviewRepository = reviewRepository;
        this.passwordEncoder = passwordEncoder;
        this.notificationService = notificationService;
        this.activityLogService = activityLogService;
    }

    @Override
    @Transactional
    public void run(String... args) {
        seedServiceCategories();
        seedUsersAndSampleData();
    }

    private void seedServiceCategories() {
        if (serviceCategoryRepository.count() > 0) {
            return;
        }

        createCategory(
                "GOVERNMENT_SERVICES",
                "Government Services",
                "Step-by-step guidance for pension forms, Aadhaar/PAN updates, birth & income certificates, and online government portals.",
                "Application form assistance, Certificate application assistance, Government document guidance, Online application assistance, Understanding government procedures",
                "Please bring original government ID cards for official counter verification. Assistants only help fill and explain official forms.",
                new BigDecimal("60.00"),
                "bi-bank2"
        );

        createCategory(
                "RAILWAY_ASSISTANCE",
                "Railway Assistance",
                "On-ground station support for coach & platform identification, boarding help for senior citizens, and ticket guidance.",
                "Coach identification, Train boarding assistance, Platform guidance, Railway travel information, Ticket-related guidance",
                "Note: Assistants provide on-station guidance and help read official display boards/NTES updates. Quick Help does not fabricate live railway schedules.",
                new BigDecimal("60.00"),
                "bi-train-front"
        );

        createCategory(
                "BANKING_ASSISTANCE",
                "Banking Assistance",
                "Trusted support for deposit/withdrawal slips, KYC paperwork, passbook & receipt explanation, and basic digital banking guidance.",
                "Bank form assistance, Receipt understanding, Banking paperwork, Digital banking guidance, Assistance understanding banking procedures",
                "CRITICAL SAFETY RULE: Assistants must NEVER ask for or collect ATM PINs, OTPs, Passwords, UPI PINs, or Banking credentials. Never share your PIN/OTP with anyone.",
                new BigDecimal("60.00"),
                "bi-cash-coin"
        );

        createCategory(
                "DIGITAL_SERVICES",
                "Digital Services",
                "Patient, friendly help with online forms, scanning & document uploads, smartphone basics, and utility bill portals.",
                "Online forms, Document uploads, Digital applications, Basic technology assistance",
                "Never share personal passwords or secret OTPs during digital assistance sessions.",
                new BigDecimal("60.00"),
                "bi-laptop"
        );

        createCategory(
                "GENERAL_ASSISTANCE",
                "General Assistance",
                "Compassionate everyday public-service guidance at post offices, municipal counters, hospitals, and community centers.",
                "Public-service guidance, Help for elderly citizens, Assistance with unfamiliar procedures",
                "Meet assistants only at designated public service counters during working hours.",
                new BigDecimal("60.00"),
                "bi-people"
        );
    }

    private void createCategory(
            String code, String name, String desc, String subServices,
            String safetyNotice, BigDecimal rate, String icon) {
        ServiceCategory sc = new ServiceCategory();
        sc.setCode(code);
        sc.setName(name);
        sc.setDescription(desc);
        sc.setSubServices(subServices);
        sc.setSafetyNotice(safetyNotice);
        sc.setHourlyRate(rate);
        sc.setIconName(icon);
        sc.setActive(true);
        serviceCategoryRepository.save(sc);
    }

    private void seedUsersAndSampleData() {
        if (userRepository.count() > 0) {
            return;
        }

        // 1. Admin Account
        User admin = new User();
        admin.setFullName("Quick Help Administrator");
        admin.setEmail(adminEmail.toLowerCase());
        admin.setPhone("+91 98000 00001");
        admin.setPasswordHash(passwordEncoder.encode(adminPassword));
        admin.setRole(Role.ADMIN);
        admin.setAddress("Quick Help Civic Operations Center, New Delhi");
        admin = userRepository.save(admin);

        // 2. Citizen 1: Shri Ramesh Sharma
        User citizen1 = new User();
        citizen1.setFullName("Shri Ramesh Sharma");
        citizen1.setEmail("ramesh.sharma@quickhelp.in");
        citizen1.setPhone("+91 98111 22334");
        citizen1.setPasswordHash(passwordEncoder.encode("Citizen@123"));
        citizen1.setRole(Role.CITIZEN);
        citizen1.setAddress("Block C-14, Lajpat Nagar, New Delhi");
        citizen1 = userRepository.save(citizen1);

        CitizenProfile cp1 = new CitizenProfile();
        cp1.setUser(citizen1);
        cp1.setAge(69);
        cp1.setEmergencyContactName("amit Sharma (Son)");
        cp1.setEmergencyContactPhone("+91 98111 99887");
        cp1.setPreferredLanguage("Hindi, English");
        cp1.setAccessibilityNotes("Senior citizen (69 yrs); prefers slow-paced explanation and large print reading help.");
        cp1.setAddress(citizen1.getAddress());
        citizenProfileRepository.save(cp1);

        // 3. Citizen 2: Smt. Kamala Devi
        User citizen2 = new User();
        citizen2.setFullName("Smt. Kamala Devi");
        citizen2.setEmail("kamala.devi@quickhelp.in");
        citizen2.setPhone("+91 98222 33445");
        citizen2.setPasswordHash(passwordEncoder.encode("Citizen@123"));
        citizen2.setRole(Role.CITIZEN);
        citizen2.setAddress("Sector 12, R.K. Puram, New Delhi");
        citizen2 = userRepository.save(citizen2);

        CitizenProfile cp2 = new CitizenProfile();
        cp2.setUser(citizen2);
        cp2.setAge(73);
        cp2.setEmergencyContactName("Sunita Verma (Daughter)");
        cp2.setEmergencyContactPhone("+91 98222 77665");
        cp2.setPreferredLanguage("Hindi");
        cp2.setAccessibilityNotes("Uses walking stick; needs seating near counter.");
        cp2.setAddress(citizen2.getAddress());
        citizenProfileRepository.save(cp2);

        // 4. Approved Assistant 1: Ananya Verma
        User assistant1 = new User();
        assistant1.setFullName("Ananya Verma");
        assistant1.setEmail("ananya.verma@quickhelp.in");
        assistant1.setPhone("+91 98333 44556");
        assistant1.setPasswordHash(passwordEncoder.encode("Assistant@123"));
        assistant1.setRole(Role.ASSISTANT);
        assistant1.setAddress("Connaught Place Service Zone, New Delhi");
        assistant1 = userRepository.save(assistant1);

        AssistantProfile ap1 = new AssistantProfile();
        ap1.setUser(assistant1);
        ap1.setFullName(assistant1.getFullName());
        ap1.setEmail(assistant1.getEmail());
        ap1.setPhone(assistant1.getPhone());
        ap1.setAddress(assistant1.getAddress());
        ap1.setSkills("Government pension forms, Banking KYC paperwork, Senior citizen digital literacy, Document verification guidance");
        ap1.setExperience("4 years assisting senior citizens at Citizen Facilitation Centers (Suvidha Kendras)");
        ap1.setLanguages("Hindi, English, Punjabi");
        ap1.setAvailability("Mon-Sat, 8:30 AM - 5:30 PM");
        ap1.setAvailable(true);
        ap1.setVerificationStatus(ApplicationStatus.APPROVED);
        ap1.setAdminRemarks("Background verified and approved by Civic Admin.");
        ap1.setAverageRating(5.0);
        ap1.setTotalCompletedServices(2);
        ap1.setTotalEarnings(new BigDecimal("240.00"));
        ap1.setReviewedAt(LocalDateTime.now().minusDays(10));
        assistantProfileRepository.save(ap1);

        // 5. Approved Assistant 2: Vikram Singh
        User assistant2 = new User();
        assistant2.setFullName("Vikram Singh");
        assistant2.setEmail("vikram.singh@quickhelp.in");
        assistant2.setPhone("+91 98444 55667");
        assistant2.setPasswordHash(passwordEncoder.encode("Assistant@123"));
        assistant2.setRole(Role.ASSISTANT);
        assistant2.setAddress("New Delhi Railway Station & Paharganj Zone");
        assistant2 = userRepository.save(assistant2);

        AssistantProfile ap2 = new AssistantProfile();
        ap2.setUser(assistant2);
        ap2.setFullName(assistant2.getFullName());
        ap2.setEmail(assistant2.getEmail());
        ap2.setPhone(assistant2.getPhone());
        ap2.setAddress(assistant2.getAddress());
        ap2.setSkills("Railway platform & coach identification, Senior citizen boarding help, Post office & municipal paperwork");
        ap2.setExperience("3 years as a public station Sahayak volunteer");
        ap2.setLanguages("Hindi, English, Bhojpuri");
        ap2.setAvailability("Daily, 7:00 AM - 7:00 PM");
        ap2.setAvailable(true);
        ap2.setVerificationStatus(ApplicationStatus.APPROVED);
        ap2.setAdminRemarks("Verified railway & municipal assistance volunteer.");
        ap2.setAverageRating(4.8);
        ap2.setTotalCompletedServices(1);
        ap2.setTotalEarnings(new BigDecimal("120.00"));
        ap2.setReviewedAt(LocalDateTime.now().minusDays(7));
        assistantProfileRepository.save(ap2);

        // 6. Pending Assistant 3: Priya Nair (for Admin Approval Workflow)
        User assistant3 = new User();
        assistant3.setFullName("Priya Nair");
        assistant3.setEmail("priya.nair@quickhelp.in");
        assistant3.setPhone("+91 98555 66778");
        assistant3.setPasswordHash(passwordEncoder.encode("Assistant@123"));
        assistant3.setRole(Role.ASSISTANT);
        assistant3.setAddress("Dwarka Sector 10, New Delhi");
        assistant3 = userRepository.save(assistant3);

        AssistantProfile ap3 = new AssistantProfile();
        ap3.setUser(assistant3);
        ap3.setFullName(assistant3.getFullName());
        ap3.setEmail(assistant3.getEmail());
        ap3.setPhone(assistant3.getPhone());
        ap3.setAddress(assistant3.getAddress());
        ap3.setSkills("Online certificate applications, Digital portals, Banking slip assistance");
        ap3.setExperience("2 years working at community digital literacy kiosk");
        ap3.setLanguages("English, Hindi, Malayalam");
        ap3.setAvailability("Mon-Fri, 9:00 AM - 5:00 PM");
        ap3.setAvailable(true);
        ap3.setVerificationStatus(ApplicationStatus.PENDING);
        ap3.setAdminRemarks("Awaiting admin verification.");
        assistantProfileRepository.save(ap3);

        // Fetch seeded categories
        ServiceCategory govCat = serviceCategoryRepository.findByCodeIgnoreCase("GOVERNMENT_SERVICES").orElseThrow();
        ServiceCategory railCat = serviceCategoryRepository.findByCodeIgnoreCase("RAILWAY_ASSISTANCE").orElseThrow();
        ServiceCategory bankCat = serviceCategoryRepository.findByCodeIgnoreCase("BANKING_ASSISTANCE").orElseThrow();
        ServiceCategory digiCat = serviceCategoryRepository.findByCodeIgnoreCase("DIGITAL_SERVICES").orElseThrow();

        // Seed Booking 1: COMPLETED Government Services booking (2 hours = ₹120)
        Booking b1 = new Booking();
        b1.setBookingCode("QH-2026-1001");
        b1.setCitizen(citizen1);
        b1.setAssistant(assistant1);
        b1.setServiceCategory(govCat);
        b1.setSubService("Application form assistance");
        b1.setServiceDescription("Assistance filling out Senior Citizen Life Certificate (Jeevan Pramaan) and pension renewal form at District Center.");
        b1.setBookingDate(LocalDate.now().minusDays(3));
        b1.setBookingTime(LocalTime.of(10, 0));
        b1.setDurationHours(2);
        b1.setLocation("District Collectorate Suvidha Kendra, Lajpat Nagar, New Delhi");
        b1.setInstructions("Please meet near Counter No. 2 entrance. I will carry my pension book.");
        b1.setHourlyRate(new BigDecimal("60.00"));
        b1.setTotalAmount(new BigDecimal("120.00"));
        b1.setStatus(BookingStatus.COMPLETED);
        b1.setAcceptedAt(LocalDateTime.now().minusDays(4));
        b1.setStartedAt(LocalDateTime.now().minusDays(3).withHour(10).withMinute(0));
        b1.setCompletedAt(LocalDateTime.now().minusDays(3).withHour(12).withMinute(0));
        b1 = bookingRepository.save(b1);

        Payment p1 = new Payment();
        p1.setBooking(b1);
        p1.setAmount(new BigDecimal("120.00"));
        p1.setPaymentMethod("CASH_AFTER_SERVICE");
        p1.setTransactionReference("TXN-QH1001A");
        p1.setStatus(PaymentStatus.PAID);
        p1.setNotes("2 hours × ₹60/hr = ₹120 paid after service completion.");
        paymentRepository.save(p1);

        Review r1 = new Review();
        r1.setBooking(b1);
        r1.setCitizen(citizen1);
        r1.setAssistant(assistant1);
        r1.setRating(5);
        r1.setFeedback("Ananya was extraordinarily patient and respectful. She explained every column of my pension life certificate form clearly and helped me submit it in under 2 hours.");
        r1.setComplaint(false);
        r1.setComplaintStatus("NONE");
        reviewRepository.save(r1);

        // Seed Booking 2: COMPLETED Banking Assistance booking (2 hours = ₹120)
        Booking b2 = new Booking();
        b2.setBookingCode("QH-2026-1002");
        b2.setCitizen(citizen2);
        b2.setAssistant(assistant1);
        b2.setServiceCategory(bankCat);
        b2.setSubService("Bank form assistance");
        b2.setServiceDescription("Help filling out KYC update form and understanding fixed deposit renewal receipt at SBI branch.");
        b2.setBookingDate(LocalDate.now().minusDays(2));
        b2.setBookingTime(LocalTime.of(11, 0));
        b2.setDurationHours(2);
        b2.setLocation("State Bank of India, R.K. Puram Main Branch, New Delhi");
        b2.setInstructions("Need help reading small print on FD renewal slip. Never sharing PIN/OTP.");
        b2.setHourlyRate(new BigDecimal("60.00"));
        b2.setTotalAmount(new BigDecimal("120.00"));
        b2.setStatus(BookingStatus.COMPLETED);
        b2.setAcceptedAt(LocalDateTime.now().minusDays(3));
        b2.setStartedAt(LocalDateTime.now().minusDays(2).withHour(11).withMinute(0));
        b2.setCompletedAt(LocalDateTime.now().minusDays(2).withHour(13).withMinute(0));
        b2 = bookingRepository.save(b2);

        Payment p2 = new Payment();
        p2.setBooking(b2);
        p2.setAmount(new BigDecimal("120.00"));
        p2.setPaymentMethod("CASH_AFTER_SERVICE");
        p2.setTransactionReference("TXN-QH1002B");
        p2.setStatus(PaymentStatus.PAID);
        p2.setNotes("2 hours × ₹60/hr = ₹120 paid.");
        paymentRepository.save(p2);

        Review r2 = new Review();
        r2.setBooking(b2);
        r2.setCitizen(citizen2);
        r2.setAssistant(assistant1);
        r2.setRating(5);
        r2.setFeedback("Very helpful and trustworthy! She helped me complete my KYC paperwork and clearly reminded me never to share my OTP or PIN with anyone.");
        r2.setComplaint(false);
        r2.setComplaintStatus("NONE");
        reviewRepository.save(r2);

        // Seed Booking 3: ACCEPTED Railway Assistance booking for tomorrow (2 hours = ₹120)
        Booking b3 = new Booking();
        b3.setBookingCode("QH-2026-1003");
        b3.setCitizen(citizen1);
        b3.setAssistant(assistant2);
        b3.setServiceCategory(railCat);
        b3.setSubService("Coach identification & Train boarding assistance");
        b3.setServiceDescription("Need help locating platform and B2 AC Coach for my morning train journey, and reading reservation chart.");
        b3.setBookingDate(LocalDate.now().plusDays(1));
        b3.setBookingTime(LocalTime.of(9, 30));
        b3.setDurationHours(2);
        b3.setLocation("New Delhi Railway Station, Ajmeri Gate Concourse Help Desk");
        b3.setInstructions("I have knee pain and walk slowly; please meet me at the Senior Citizen Concourse Gate.");
        b3.setHourlyRate(new BigDecimal("60.00"));
        b3.setTotalAmount(new BigDecimal("120.00"));
        b3.setStatus(BookingStatus.ACCEPTED);
        b3.setAcceptedAt(LocalDateTime.now().minusHours(3));
        b3 = bookingRepository.save(b3);

        Payment p3 = new Payment();
        p3.setBooking(b3);
        p3.setAmount(new BigDecimal("120.00"));
        p3.setPaymentMethod("CASH_AFTER_SERVICE");
        p3.setTransactionReference("TXN-QH1003C");
        p3.setStatus(PaymentStatus.PENDING);
        p3.setNotes("2 hours × ₹60/hr = ₹120 due upon completion.");
        paymentRepository.save(p3);

        // Seed Booking 4: PENDING Digital Services booking (1 hour = ₹60)
        Booking b4 = new Booking();
        b4.setBookingCode("QH-2026-1004");
        b4.setCitizen(citizen1);
        b4.setAssistant(assistant1);
        b4.setServiceCategory(digiCat);
        b4.setSubService("Document uploads & Online forms");
        b4.setServiceDescription("Need help scanning and uploading my senior citizen health card renewal documents on the official portal.");
        b4.setBookingDate(LocalDate.now().plusDays(2));
        b4.setBookingTime(LocalTime.of(14, 0));
        b4.setDurationHours(1);
        b4.setLocation("Citizen Seva Kendra, Lajpat Nagar Phase II, New Delhi");
        b4.setInstructions("Bringing physical copies of medical card and address proof.");
        b4.setHourlyRate(new BigDecimal("60.00"));
        b4.setTotalAmount(new BigDecimal("60.00"));
        b4.setStatus(BookingStatus.PENDING);
        b4 = bookingRepository.save(b4);

        Payment p4 = new Payment();
        p4.setBooking(b4);
        p4.setAmount(new BigDecimal("60.00"));
        p4.setPaymentMethod("CASH_AFTER_SERVICE");
        p4.setTransactionReference("TXN-QH1004D");
        p4.setStatus(PaymentStatus.PENDING);
        p4.setNotes("1 hour × ₹60/hr = ₹60 estimated.");
        paymentRepository.save(p4);

        // Seed Notifications
        notificationService.createNotification(
                citizen1,
                "Booking Accepted (QH-2026-1003)",
                "Assistant Vikram Singh has accepted your Railway Assistance booking for " + b3.getBookingDate() + " at 09:30.",
                NotificationType.BOOKING_ACCEPTED,
                b3.getId()
        );
        notificationService.createNotification(
                assistant1,
                "New Booking Request (QH-2026-1004)",
                "Shri Ramesh Sharma requested Digital Services (1 hr — ₹60) on " + b4.getBookingDate() + " at 14:00.",
                NotificationType.BOOKING_CREATED,
                b4.getId()
        );
        notificationService.createNotification(
                assistant3,
                "Application Under Admin Review",
                "Welcome Priya! Your assistant application is currently PENDING verification by our Admin team.",
                NotificationType.SYSTEM,
                null
        );

        activityLogService.log(admin, "SYSTEM_INITIALIZED", "System", 1L,
                "Quick Help platform initialized with 5 service categories, demo citizens, assistants, and sample bookings.");
    }
}
