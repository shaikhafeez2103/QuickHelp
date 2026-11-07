package com.quickhelp.dto;

public class BookingActionRequest {
    private String reason;
    private String remarks;

    public BookingActionRequest() {}

    public String getReason() { return reason; }
    public void setReason(String reason) { this.reason = reason; }

    public String getRemarks() { return remarks; }
    public void setRemarks(String remarks) { this.remarks = remarks; }
}
