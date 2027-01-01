package com.msp.services;

import com.msp.payloads.dtos.ShiftReportDto;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

public interface ShiftService {
    record Close(UUID shiftId, java.math.BigDecimal countedCash, Long ledgerVersion, String note) {}
    ShiftReportDto startShift(java.math.BigDecimal openingFloat) throws Exception;
    ShiftReportDto endShift(Close input) throws Exception;
    default ShiftReportDto review(UUID id) { throw new org.springframework.web.server.ResponseStatusException(org.springframework.http.HttpStatus.NOT_FOUND); }
    default void payout(UUID id) { throw new org.springframework.web.server.ResponseStatusException(org.springframework.http.HttpStatus.NOT_FOUND); }
    ShiftReportDto getShiftReportById(UUID id) throws Exception;
    Page<ShiftReportDto> getAllShiftReports(Pageable pageable);
    List<ShiftReportDto> getShiftReportByBranchId(UUID branchId);
    List<ShiftReportDto> getShiftReportByCashierId(UUID cashierId);
    ShiftReportDto getCurrentShiftProgress(UUID cashierId) throws Exception;
    ShiftReportDto getShiftByCashierAndDate(UUID cashierId, LocalDateTime date) throws Exception;
}
