package com.msp.impls;

import com.msp.enums.*;
import com.msp.models.*;
import com.msp.payloads.dtos.*;
import com.msp.repositories.*;
import com.msp.services.*;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Profile;
import org.springframework.data.domain.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.time.*;
import java.util.*;
import static org.springframework.http.HttpStatus.*;

@Service
@Profile("demo")
@Transactional(rollbackFor = Exception.class)
@RequiredArgsConstructor
public class Register implements ShiftService {
    private final JdbcTemplate db;
    private final UserService users;
    private final ShiftReportRepository shifts;
    private final RefundRepository refunds;

    public static long rwf(BigDecimal amount) {
        try {
            long n = amount.longValueExact();
            if (n >= 0 && n <= 9007199254740991L) return n;
        } catch (ArithmeticException | NullPointerException ignored) {}
        throw new ResponseStatusException(BAD_REQUEST, "Enter a nonnegative whole RWF amount");
    }

    public static void require(boolean ok) {
        if (!ok) throw new ResponseStatusException(FORBIDDEN, "Outside register scope");
    }

    private User actor() {
        try {
            User u = users.getCurrentUser();
            require(u.getBranch() != null && u.getTenantId() != null
                    && u.getTenantId().equals(u.getBranch().getTenantId())
                    && u.getUserStatus() == EUserStatus.ACTIVE);
            return u;
        } catch (com.msp.exceptions.UserException ex) {
            throw new ResponseStatusException(FORBIDDEN);
        }
    }

    // One lock order for checkout, return, payout, review and close.
    public User lock() {
        User u = actor();
        db.queryForObject("select id from branches where id=? for update", UUID.class, u.getBranch().getId());
        return u;
    }

    public ShiftReport active(User u) {
        require(u.getRole() == EUserRole.ROLE_BRANCH_CASHIER);
        ShiftReport s = shifts.findTopByCashierAndShiftEndIsNullOrderByShiftStartDesc(u)
                .orElseThrow(() -> new ResponseStatusException(CONFLICT, "No open shift"));
        scope(u,s);
        require(s.getOpeningFloat() != null);
        return s;
    }

    private void scope(User u, ShiftReport s) {
        require(u.getTenantId().equals(s.getTenantId()) && u.getBranch().getId().equals(s.getBranch().getId())
                && (u.getRole() == EUserRole.ROLE_BRANCH_MANAGER || u.getId().equals(s.getCashier().getId())));
    }

    public ShiftReportDto startShift(BigDecimal opening) {
        User u = lock();
        require(u.getRole() == EUserRole.ROLE_BRANCH_CASHIER);
        if (shifts.findTopByCashierAndShiftEndIsNullOrderByShiftStartDesc(u).isPresent())
            throw new ResponseStatusException(CONFLICT, "Shift already open");
        return report(shifts.saveAndFlush(ShiftReport.builder().cashier(u).tenantId(u.getTenantId())
                .branch(u.getBranch()).openingFloat(rwf(opening)).shiftStart(LocalDateTime.now(ZoneOffset.UTC)).build()));
    }

    private ShiftReportDto report(ShiftReport s) {
        scope(actor(),s);
        ShiftReportDto d = ShiftReportDto.builder().id(s.getId()).branchId(s.getBranch().getId())
                .cashierId(s.getCashier().getId()).shiftStart(s.getShiftStart()).shiftEnd(s.getShiftEnd())
                .openingFloat(s.getOpeningFloat()).countedCash(s.getCountedCash()).closeNote(s.getCloseNote())
                .reviewedBy(s.getReviewedBy()).reviewedAt(s.getReviewedAt())
                .totalSales(s.getTotalSales()).netSale(s.getNetSale()).totalOrders(s.getTotalOrders())
                .totalRefunds(s.getTotalRefunds()).build();
        if (s.getOpeningFloat() == null) return d;
        long sales = 0, cash = s.getOpeningFloat(), paid = 0, version = 0;
        Map<EPaymentType,PaymentSummary> summary = new EnumMap<>(EPaymentType.class);
        var rows = db.queryForList("select * from register_entries where shift_id=? order by id",s.getId());
        int count = 0;
        for (var row : rows) {
            long amount = (long) row.get("amount");
            version = (long) row.get("id");
            var type = EPaymentType.valueOf((String)row.get("tender"));
            if (row.get("refund_id") != null) {
                paid = Math.addExact(paid,amount);
                if (type == EPaymentType.CASH) cash = Math.subtractExact(cash,amount);
                continue;
            }
            sales = Math.addExact(sales,amount);
            rwf(BigDecimal.valueOf(sales));
            if (type == EPaymentType.CASH) cash = Math.addExact(cash,amount);
            count++;
            var p = summary.computeIfAbsent(type,t -> {
                var item = new PaymentSummary();
                item.setType(t);
                item.setTransactionCount(0);
                item.setTotalAmount(0.0);
                return item;
            });
            p.setTotalAmount(p.getTotalAmount()+amount);
            p.setTransactionCount(p.getTransactionCount()+1);
        }
        for (var p : summary.values()) p.setPercentage(sales == 0 ? 0.0 : p.getTotalAmount()*100/sales);
        d.setPaymentSummaries(new ArrayList<>(summary.values()));
        d.setTotalSales((double)sales);
        d.setTotalRefunds((double)paid);
        d.setTotalOrders(count);
        d.setNetSale((double)(sales-paid));
        d.setLedgerVersion(version);
        d.setExpectedCash(s.getExpectedCash() == null ? cash : s.getExpectedCash());
        if (s.getCountedCash() != null) d.setVariance(Math.subtractExact(s.getCountedCash(),d.getExpectedCash()));
        return d;
    }

    private ShiftReport find(UUID id) {
        return shifts.findById(id).orElseThrow(() -> new ResponseStatusException(NOT_FOUND));
    }

    public ShiftReportDto endShift(Close input) {
        User u = lock();
        require(input != null && input.shiftId()!=null && u.getRole()==EUserRole.ROLE_BRANCH_CASHIER);
        ShiftReport s = find(input.shiftId());
        ShiftReportDto d = report(s);
        long counted = rwf(input.countedCash());
        String note = Objects.toString(input.note(),"").strip();
        if (s.getOpeningFloat()==null || !Objects.equals(input.ledgerVersion(),d.getLedgerVersion()))
            throw new ResponseStatusException(CONFLICT,"Reload and recount");
        if (s.getShiftEnd()!=null) {
            if (Objects.equals(s.getCountedCash(),counted) && note.equals(s.getCloseNote())) return d;
            throw new ResponseStatusException(CONFLICT,"Shift already closed");
        }
        if (note.length()>500 || (counted!=d.getExpectedCash() && note.isBlank()))
            throw new ResponseStatusException(BAD_REQUEST,"Explain the variance in 1–500 characters");
        s.setExpectedCash(d.getExpectedCash());
        s.setCountedCash(counted);
        s.setCloseNote(note);
        s.setShiftEnd(LocalDateTime.now(ZoneOffset.UTC));
        s.setTotalSales(d.getTotalSales());
        s.setTotalOrders(d.getTotalOrders());
        s.setTotalRefunds(d.getTotalRefunds());
        s.setNetSale(d.getNetSale());
        return report(s);
    }

    public ShiftReportDto review(UUID id) {
        User u = lock();
        ShiftReport s = find(id);
        var d = report(s);
        require(u.getRole()==EUserRole.ROLE_BRANCH_MANAGER && !u.getId().equals(d.getCashierId())
                && d.getVariance()!=null && d.getVariance()!=0);
        if (s.getReviewedBy()==null) {
            s.setReviewedBy(u.getId());
            s.setReviewedAt(Instant.now());
        }
        return report(s);
    }

    public UUID priorSale(ShiftReport shift, OrderDto input) {
        require(shift.getId().equals(input.getShiftId()) && input.getRequestId()!=null
                && input.getCustomerId()==null && input.getPaymentType()!=null
                && input.getItems()!=null && !input.getItems().isEmpty());
        var ids = db.queryForList("select order_id from register_entries where shift_id=? and request_id=?",
                UUID.class,shift.getId(),input.getRequestId());
        return ids.isEmpty() ? null : ids.getFirst();
    }

    public void settle(ShiftReport shift, Order order, UUID requestId) {
        db.update("insert into register_entries(shift_id,order_id,request_id,tender,amount) values(?,?,?,?,?)",
                shift.getId(),order.getId(),requestId,order.getPaymentType().name(),
                rwf(BigDecimal.valueOf(order.getTotalAmount())));
    }

    public void checkReturn(User u, Order order) {
        active(u);
        require(u.getTenantId().equals(order.getTenantId()) && u.getBranch().getId().equals(order.getBranch().getId()));
        if (order.getStatus()!=EOrderStatus.COMPLETED)
            throw new ResponseStatusException(CONFLICT,"Order already returned or unsettled");
    }

    public void payout(UUID id) {
        User u = lock();
        ShiftReport s = active(u);
        Refund r = refunds.findById(id).orElseThrow(() -> new ResponseStatusException(NOT_FOUND));
        require(u.getTenantId().equals(r.getTenantId()) && u.getBranch().getId().equals(r.getBranch().getId())
                && r.getStatus()==ERefundStatus.COMPLETED && r.isRestocked()
                && r.getPaymentType()==EPaymentType.CASH);
        if (r.getShiftReport()!=null) return;
        require(r.getOrder().getPaymentType()==EPaymentType.CASH
                && u.getTenantId().equals(r.getOrder().getTenantId())
                && u.getBranch().getId().equals(r.getOrder().getBranch().getId()));
        r.setShiftReport(s);
        db.update("insert into register_entries(shift_id,order_id,refund_id,tender,amount) values(?,?,?,'CASH',?)",
                s.getId(),r.getOrder().getId(),id,rwf(BigDecimal.valueOf(r.getAmount())));
    }

    public ShiftReportDto getCurrentShiftProgress(UUID ignored) { return report(active(actor())); }
    public ShiftReportDto getShiftReportById(UUID id) { return report(find(id)); }
    public List<ShiftReportDto> getShiftReportByBranchId(UUID id) {
        User u = actor();
        require(u.getRole()==EUserRole.ROLE_BRANCH_MANAGER && u.getBranch().getId().equals(id));
        return shifts.findByBranchId(id).stream().map(this::report).toList();
    }
    public List<ShiftReportDto> getShiftReportByCashierId(UUID id) {
        require(actor().getId().equals(id));
        return shifts.findByCashierId(id).stream().map(this::report)
                .sorted(Comparator.comparing(ShiftReportDto::getShiftStart).reversed()).toList();
    }
    public ShiftReportDto getShiftByCashierAndDate(UUID id, LocalDateTime date) {
        return getShiftReportByCashierId(id).stream().filter(s -> s.getShiftStart().plusHours(2)
                .toLocalDate().equals(date.toLocalDate())).findFirst().orElseThrow(() -> new ResponseStatusException(NOT_FOUND));
    }
    public Page<ShiftReportDto> getAllShiftReports(Pageable page) {
        throw new ResponseStatusException(FORBIDDEN);
    }
}
