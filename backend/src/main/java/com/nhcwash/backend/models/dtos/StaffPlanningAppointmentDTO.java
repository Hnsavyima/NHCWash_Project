package com.nhcwash.backend.models.dtos;

import lombok.Data;

@Data
public class StaffPlanningAppointmentDTO {
    private Long id;
    private Long orderId;
    private String appointmentType;
    private String status;
    private String slotStartAt;
    private String slotEndAt;
    private String slotType;
    private String clientName;
    private String addressSummary;
    /** HOME_DELIVERY or IN_STORE — lets staff tell a home round from an in-store drop-off/collection. */
    private String fulfillmentMode;
}
