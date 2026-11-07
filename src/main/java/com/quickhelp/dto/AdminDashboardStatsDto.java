package com.quickhelp.dto;

import java.math.BigDecimal;
import java.util.Map;

public class AdminDashboardStatsDto {
    private long totalCitizens;
    private long totalAssistants;
    private long approvedAssistants;
    private long pendingAssistantApplications;
    private long rejectedAssistantApplications;

    private long totalBookings;
    private long pendingBookings;
    private long acceptedBookings;
    private long inProgressBookings;
    private long completedBookings;
    private long cancelledBookings;
    private long rejectedBookings;

    private BigDecimal totalRevenue;
    private BigDecimal defaultHourlyRate;
    private long totalReviews;
    private long openComplaints;

    private Map<String, Long> bookingsByCategory;
    private Map<String, Long> bookingsByStatus;

    public AdminDashboardStatsDto() {}

    public long getTotalCitizens() { return totalCitizens; }
    public void setTotalCitizens(long totalCitizens) { this.totalCitizens = totalCitizens; }

    public long getTotalAssistants() { return totalAssistants; }
    public void setTotalAssistants(long totalAssistants) { this.totalAssistants = totalAssistants; }

    public long getApprovedAssistants() { return approvedAssistants; }
    public void setApprovedAssistants(long approvedAssistants) { this.approvedAssistants = approvedAssistants; }

    public long getPendingAssistantApplications() { return pendingAssistantApplications; }
    public void setPendingAssistantApplications(long pendingAssistantApplications) { this.pendingAssistantApplications = pendingAssistantApplications; }

    public long getRejectedAssistantApplications() { return rejectedAssistantApplications; }
    public void setRejectedAssistantApplications(long rejectedAssistantApplications) { this.rejectedAssistantApplications = rejectedAssistantApplications; }

    public long getTotalBookings() { return totalBookings; }
    public void setTotalBookings(long totalBookings) { this.totalBookings = totalBookings; }

    public long getPendingBookings() { return pendingBookings; }
    public void setPendingBookings(long pendingBookings) { this.pendingBookings = pendingBookings; }

    public long getAcceptedBookings() { return acceptedBookings; }
    public void setAcceptedBookings(long acceptedBookings) { this.acceptedBookings = acceptedBookings; }

    public long getInProgressBookings() { return inProgressBookings; }
    public void setInProgressBookings(long inProgressBookings) { this.inProgressBookings = inProgressBookings; }

    public long getCompletedBookings() { return completedBookings; }
    public void setCompletedBookings(long completedBookings) { this.completedBookings = completedBookings; }

    public long getCancelledBookings() { return cancelledBookings; }
    public void setCancelledBookings(long cancelledBookings) { this.cancelledBookings = cancelledBookings; }

    public long getRejectedBookings() { return rejectedBookings; }
    public void setRejectedBookings(long rejectedBookings) { this.rejectedBookings = rejectedBookings; }

    public BigDecimal getTotalRevenue() { return totalRevenue; }
    public void setTotalRevenue(BigDecimal totalRevenue) { this.totalRevenue = totalRevenue; }

    public BigDecimal getDefaultHourlyRate() { return defaultHourlyRate; }
    public void setDefaultHourlyRate(BigDecimal defaultHourlyRate) { this.defaultHourlyRate = defaultHourlyRate; }

    public long getTotalReviews() { return totalReviews; }
    public void setTotalReviews(long totalReviews) { this.totalReviews = totalReviews; }

    public long getOpenComplaints() { return openComplaints; }
    public void setOpenComplaints(long openComplaints) { this.openComplaints = openComplaints; }

    public Map<String, Long> getBookingsByCategory() { return bookingsByCategory; }
    public void setBookingsByCategory(Map<String, Long> bookingsByCategory) { this.bookingsByCategory = bookingsByCategory; }

    public Map<String, Long> getBookingsByStatus() { return bookingsByStatus; }
    public void setBookingsByStatus(Map<String, Long> bookingsByStatus) { this.bookingsByStatus = bookingsByStatus; }
}
