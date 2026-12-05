
package com.SFM.KIP.service;

import com.SFM.KIP.dto.AppointmentSlot;
import com.SFM.KIP.entity.*;
import com.SFM.KIP.repository.*;

import jakarta.persistence.EntityNotFoundException;

import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;

@Service
public class AppointmentService {

    private static final int SLOT_DURATION = 30;
    private static final int SEARCH_DAYS = 90;

    private final AppointmentRepository appointmentRepository;
    private final DutyShiftRepository dutyShiftRepository;
    private final UserRepository userRepository;
    private final DepartmentRepository departmentRepository;

    public AppointmentService(
            AppointmentRepository appointmentRepository,
            DutyShiftRepository dutyShiftRepository,
            UserRepository userRepository,
            DepartmentRepository departmentRepository
    ) {
        this.appointmentRepository = appointmentRepository;
        this.dutyShiftRepository = dutyShiftRepository;
        this.userRepository = userRepository;
        this.departmentRepository = departmentRepository;
    }

    public List<Department> getDepartments() {
        return departmentRepository.findAll();
    }

    public List<User> getDoctors(Long departmentId) {

        if (!departmentRepository.existsById(departmentId)) {
            throw new EntityNotFoundException("A részleg nem található.");
        }

        return userRepository.findActiveDoctorsByDepartmentId(departmentId);
    }

    public List<AppointmentSlot> getAvailableSlots(Long doctorId) {

        User doctor = getAvailableDoctor(doctorId);

        LocalDate today = LocalDate.now();
        LocalDate lastDay = today.plusDays(SEARCH_DAYS);
        LocalDateTime now = LocalDateTime.now();

        List<DutyShift> dutyShifts =
                dutyShiftRepository
                        .findByEmployee_IdAndStatusAndDateBetweenOrderByDateAscStartTimeAsc(
                                doctorId,
                                DutyStatus.APPROVED,
                                today,
                                lastDay
                        );

        List<AppointmentSlot> availableSlots = new ArrayList<>();

        for (DutyShift shift : dutyShifts) {

            LocalTime currentTime = shift.getStartTime();
            LocalTime endTime = shift.getEndTime();

            while (!currentTime.plusMinutes(SLOT_DURATION).isAfter(endTime)) {

                LocalDateTime slotStart =
                        LocalDateTime.of(shift.getDate(), currentTime);

                LocalDateTime slotEnd =
                        slotStart.plusMinutes(SLOT_DURATION);

                if (slotStart.isAfter(now)) {

                    boolean occupied =
                            appointmentRepository.isSlotOccupied(
                                    doctor.getId(),
                                    slotStart,
                                    slotEnd,
                                    AppointmentStatus.CANCELLED
                            );

                    if (!occupied) {

                        String label = slotStart.toString()
                                .replace("T", " ");

                        boolean alreadyAdded = availableSlots.stream()
                                .anyMatch(slot ->
                                        slot.startTime().equals(slotStart)
                                );

                        if (!alreadyAdded) {
                            availableSlots.add(
                                    new AppointmentSlot(slotStart, label)
                            );
                        }
                    }
                }

                currentTime = currentTime.plusMinutes(SLOT_DURATION);
            }
        }

        return availableSlots;
    }

    @Transactional
    public void bookAppointment(
            String email,
            Long doctorId,
            LocalDateTime startTime
    ) {

        User patient = getPatient(email);
        User doctor = getAvailableDoctor(doctorId);

        if (startTime == null) {
            throw new IllegalArgumentException(
                    "Érvénytelen időpont."
            );
        }

        if (doctor.getRoom() == null) {
            throw new IllegalArgumentException(
                    "A kiválasztott orvoshoz nincs rendelő hozzárendelve."
            );
        }

        LocalDate date = startTime.toLocalDate();
        LocalDateTime now = LocalDateTime.now();
        LocalDateTime endTime = startTime.plusMinutes(SLOT_DURATION);

        if (!startTime.isAfter(now)) {
            throw new IllegalArgumentException(
                    "Múltbeli időpontra nem lehet foglalni."
            );
        }

        if (startTime.getSecond() != 0
                || startTime.getNano() != 0
                || startTime.getMinute() % SLOT_DURATION != 0) {
            throw new IllegalArgumentException(
                    "Érvénytelen időpont."
            );
        }

        List<DutyShift> dutyShifts =
                dutyShiftRepository
                        .findByEmployee_IdAndStatusAndDateBetweenOrderByDateAscStartTimeAsc(
                                doctorId,
                                DutyStatus.APPROVED,
                                date,
                                date
                        );

        DutyShift selectedShift = dutyShifts.stream()
                .filter(shift ->
                        !startTime.toLocalTime().isBefore(shift.getStartTime())
                                && !endTime.toLocalTime().isAfter(shift.getEndTime())
                )
                .findFirst()
                .orElseThrow(() ->
                        new IllegalArgumentException(
                                "A kiválasztott időpont nem tartozik jóváhagyott ügyelethez."
                        )
                );

        boolean occupied =
                appointmentRepository.isSlotOccupied(
                        doctorId,
                        startTime,
                        endTime,
                        AppointmentStatus.CANCELLED
                );

        if (occupied) {
            throw new IllegalArgumentException(
                    "A kiválasztott időpont már nem elérhető."
            );
        }

        Appointment appointment = new Appointment();

        appointment.setPatient(patient);
        appointment.setDoctor(doctor);
        appointment.setDutyShift(selectedShift);
        appointment.setRoom(doctor.getRoom());
        appointment.setStartTime(startTime);
        appointment.setEndTime(endTime);
        appointment.setStatus(AppointmentStatus.BOOKED);

        appointmentRepository.save(appointment);
    }

    public List<Appointment> getMyAppointments(String email) {

        User user = userRepository.findByEmail(email)
                .orElseThrow(() ->
                        new EntityNotFoundException("A felhasználó nem található."));

        if (user.getRole() == null) {
            throw new AccessDeniedException(
                    "A felhasználónak nincs szerepköre."
            );
        }

        return switch (user.getRole().getName()) {

            case "USER" ->
                    appointmentRepository.findPatientAppointments(user.getId());

            case "DOCTOR" ->
                    appointmentRepository.findDoctorAppointments(user.getId());

            case "NURSE" -> {
                if (user.getRoom() == null) {
                    yield List.of();
                }

                yield appointmentRepository.findNurseAppointmentsByRoomId(
                        user.getRoom().getId()
                );
            }

            case "SENIOR", "DIRECTOR" -> List.of();

            default -> List.of();
        };
    }

    public String getCurrentRole(String email) {

        User user = userRepository.findByEmail(email)
                .orElseThrow(() ->
                        new EntityNotFoundException("A felhasználó nem található."));

        if (user.getRole() == null) {
            throw new AccessDeniedException(
                    "A felhasználónak nincs szerepköre."
            );
        }

        return user.getRole().getName();
    }

    @Transactional
    public void cancelAppointment(String email, Long appointmentId) {

        User patient = getPatient(email);

        Appointment appointment = appointmentRepository
                .findByIdAndPatient_Id(appointmentId, patient.getId())
                .orElseThrow(() ->
                        new EntityNotFoundException("Az időpont nem található."));

        if (appointment.getStatus() == AppointmentStatus.CANCELLED) {
            throw new IllegalArgumentException(
                    "Ez az időpont már le van mondva."
            );
        }

        appointment.setStatus(AppointmentStatus.CANCELLED);

        appointmentRepository.save(appointment);
    }

    private User getAvailableDoctor(Long doctorId) {

        User doctor = userRepository.findById(doctorId)
                .orElseThrow(() ->
                        new EntityNotFoundException("Az orvos nem található."));

        if (!doctor.isActive()
                || doctor.getRole() == null
                || !"DOCTOR".equals(doctor.getRole().getName())) {
            throw new IllegalArgumentException(
                    "A kiválasztott orvos nem elérhető."
            );
        }

        return doctor;
    }

    private User getPatient(String email) {

        User user = userRepository.findByEmail(email)
                .orElseThrow(() ->
                        new EntityNotFoundException("A felhasználó nem található."));

        if (user.getRole() == null
                || !"USER".equals(user.getRole().getName())) {
            throw new AccessDeniedException(
                    "Ehhez a művelethez beteg jogosultság szükséges."
            );
        }

        return user;
    }
}
