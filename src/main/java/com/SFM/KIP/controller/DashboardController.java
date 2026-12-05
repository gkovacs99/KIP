
package com.SFM.KIP.controller;

import com.SFM.KIP.entity.AppointmentStatus;
import com.SFM.KIP.entity.DutyStatus;
import com.SFM.KIP.entity.User;
import com.SFM.KIP.repository.AppointmentRepository;
import com.SFM.KIP.repository.DutyShiftRepository;
import com.SFM.KIP.repository.UserRepository;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;

import java.time.LocalDateTime;
import java.util.List;

@Controller
public class DashboardController {

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private DutyShiftRepository dutyShiftRepository;

    @Autowired
    private AppointmentRepository appointmentRepository;

    private User getCurrentUser(Authentication auth) {
        return userRepository.findByEmail(auth.getName())
                .orElseThrow(() -> new RuntimeException("User not found"));
    }

    @GetMapping("/dashboard")
    public String dashboard(
            Model model,
            Authentication auth,
            HttpServletRequest request
    ) {

        User currentUser = getCurrentUser(auth);
        String role = currentUser.getRole().getName();

        model.addAttribute("currentRole", role);

        model.addAttribute("upcomingAppointments", List.of());
        model.addAttribute("pendingProposals", List.of());
        model.addAttribute("pendingDuties", List.of());
        model.addAttribute("doctorAppointments", List.of());
        model.addAttribute("myConsultationDays", List.of());
        model.addAttribute("unassignedRooms", 0);
        model.addAttribute("employeeCount", 0);

        if ("USER".equals(role)) {

            model.addAttribute(
                    "upcomingAppointments",
                    appointmentRepository
                            .findByPatientAndStatusAndStartTimeAfterOrderByStartTimeAsc(
                                    currentUser,
                                    AppointmentStatus.BOOKED,
                                    LocalDateTime.now()
                            )
            );
        }

        if (!"NURSE".equals(role)) {

            model.addAttribute(
                    "myDuties",
                    dutyShiftRepository.findAllByEmployee_IdOrderByDateAscStartTimeAsc(
                            currentUser.getId()
                    )
            );
        }

        if ("NURSE".equals(role)) {

            model.addAttribute(
                    "myDuties",
                    dutyShiftRepository.findAllByNurse_IdOrderByDateAscStartTimeAsc(
                            currentUser.getId()
                    )
            );
        }

        if ("SENIOR".equals(role) || "DIRECTOR".equals(role)) {

            model.addAttribute(
                    "pendingDuties",
                    dutyShiftRepository.findAllByStatusOrderByDateAscStartTimeAsc(
                            DutyStatus.PENDING
                    )
            );
        }

        return "dashboard";
    }
}
