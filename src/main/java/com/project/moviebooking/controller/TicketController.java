package com.project.moviebooking.controller;

import com.project.moviebooking.dto.ApiResponse;
import com.project.moviebooking.repository.TicketRepository;
import org.springframework.security.access.AccessDeniedException;
import java.security.Principal;
import com.project.moviebooking.model.Ticket;
import com.project.moviebooking.service.BookingService;
import com.project.moviebooking.service.UserProfileService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * TicketController — serve ticket data to frontend
 * SOLID: S — only ticket retrieval, no other concerns
 */
@RestController
@RequestMapping("/api/tickets")
@RequiredArgsConstructor
public class TicketController {

    private final BookingService     bookingService;
    private final TicketRepository ticketRepository;
    private final UserProfileService userProfileService;

    /**
     * GET /api/tickets/{ticketId}
     * Get a ticket by its ID — used by Ticket page
     */
    @GetMapping("/{ticketId}")
    public ResponseEntity<ApiResponse<Ticket>> getTicket(@PathVariable String ticketId, Principal principal) {
        return ResponseEntity.ok(ApiResponse.success("Ticket found",
                ownedTicket(bookingService.getTicketById(ticketId), principal)));
    }

    /**
     * GET /api/tickets/booking/{bookingId}
     * Get ticket by booking ID
     */
    @GetMapping("/booking/{bookingId}")
    public ResponseEntity<ApiResponse<Ticket>> getTicketByBooking(@PathVariable String bookingId, Principal principal) {
        return ResponseEntity.ok(ApiResponse.success("Ticket found",
                ownedTicket(bookingService.getTicketByBookingId(bookingId), principal)));
    }

    /**
     * GET /api/tickets/my
     * Get all tickets for logged-in user
     */
    @GetMapping("/my")
    public ResponseEntity<ApiResponse<List<Ticket>>> getMyTickets(
            Principal principal) {
        String userId = userProfileService.getUserByEmail(principal.getName()).getId();
        return ResponseEntity.ok(ApiResponse.success("Your tickets",
                bookingService.getTicketsByUser(userId)));
    }

    /**
     * GET /api/tickets/admin/all — admin only
     */
    @GetMapping("/admin/all")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<ApiResponse<List<Ticket>>> getAllTickets() {
        return ResponseEntity.ok(ApiResponse.success("Tickets", ticketRepository.findAll()));
    }

    private Ticket ownedTicket(Ticket ticket, Principal principal) {
        if (!ticket.getUserId().equals(userProfileService.getUserByEmail(principal.getName()).getId())) {
            throw new AccessDeniedException("Ticket access denied.");
        }
        return ticket;
    }
}
