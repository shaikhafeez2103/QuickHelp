package com.quickhelp.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

public class CreateBookingRequest {

    @NotNull(message = "Service category is required")
    private Long serviceCategoryId;

    private Long preferredAssistantId; // Optional: Citizen may select a preferred approved assistant or leave open

    private String subService;

    @NotBlank(message = "Service description is required")
    private String serviceDescription;

    @NotBlank(message = "Booking date is required (YYYY-MM-DD)")
    private String bookingDate;

    @NotBlank(message = "Booking time is required (HH:mm)")
    private String bookingTime;

    @NotNull(message = "Duration in hours is required")
    @Min(value = 1, message = "Minimum booking duration is 1 hour")
    @Max(value = 8, message = "Maximum booking duration is 8 hours")
    private Integer durationHours;

    @NotBlank(message = "Service location is required")
    private String location;

    private String instructions;
    private String paymentMethod;

    public CreateBookingRequest() {}

    public Long getServiceCategoryId() { return serviceCategoryId; }
    public void setServiceCategoryId(Long serviceCategoryId) { this.serviceCategoryId = serviceCategoryId; }

    public Long getPreferredAssistantId() { return preferredAssistantId; }
    public void setPreferredAssistantId(Long preferredAssistantId) { this.preferredAssistantId = preferredAssistantId; }

    public String getSubService() { return subService; }
    public void setSubService(String subService) { this.subService = subService; }

    public String getServiceDescription() { return serviceDescription; }
    public void setServiceDescription(String serviceDescription) { this.serviceDescription = serviceDescription; }

    public String getBookingDate() { return bookingDate; }
    public void setBookingDate(String bookingDate) { this.bookingDate = bookingDate; }

    public String getBookingTime() { return bookingTime; }
    public void setBookingTime(String bookingTime) { this.bookingTime = bookingTime; }

    public Integer getDurationHours() { return durationHours; }
    public void setDurationHours(Integer durationHours) { this.durationHours = durationHours; }

    public String getLocation() { return location; }
    public void setLocation(String location) { this.location = location; }

    public String getInstructions() { return instructions; }
    public void setInstructions(String instructions) { this.instructions = instructions; }

    public String getPaymentMethod() { return paymentMethod; }
    public void setPaymentMethod(String paymentMethod) { this.paymentMethod = paymentMethod; }
}
