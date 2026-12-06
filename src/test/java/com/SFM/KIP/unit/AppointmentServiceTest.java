package com.SFM.KIP.unit;

import com.SFM.KIP.entity.*;
import com.SFM.KIP.repository.*;
import jakarta.persistence.EntityNotFoundException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import com.SFM.KIP.service.AppointmentService;
import org.springframework.security.access.AccessDeniedException;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class AppointmentServiceTest {

    private static final String PATIENT_EMAIL = "beteg@kip.hu";
    private static final long DOCTOR_ID = 2L;

    @Mock private AppointmentRepository appointmentRepository;
    @Mock private DutyShiftRepository dutyShiftRepository;
    @Mock private UserRepository userRepository;
    @Mock private DepartmentRepository departmentRepository;

    @InjectMocks
    private AppointmentService appointmentService;

    private User patient;
    private User doctor;
    private Room room;

    // ---------- Előkészítés ----------

    /** Minden teszt előtt: egy beteg, egy aktív orvos rendelővel. */
    @BeforeEach
    void prepareUsers() {
        room = new Room();
        room.setId(1L);
        room.setName("101-es rendelő");

        patient = user(1L, PATIENT_EMAIL, "USER");

        doctor = user(DOCTOR_ID, "orvos@kip.hu", "DOCTOR");
        doctor.setActive(true);
        doctor.setRoom(room);

        lenient().when(userRepository.findByEmail(PATIENT_EMAIL)).thenReturn(Optional.of(patient));
        lenient().when(userRepository.findById(DOCTOR_ID)).thenReturn(Optional.of(doctor));
    }

    private static User user(Long id, String email, String roleName) {
        Role role = new Role();
        role.setName(roleName);

        User user = new User();
        user.setId(id);
        user.setEmail(email);
        user.setRole(role);
        return user;
    }

    private LocalDateTime futureStartTime() {
        return LocalDate.now().plusDays(2).atTime(10, 0);
    }

    /** A megadott napra visszaadja a listát az orvos jóváhagyott ügyeleteiként. */
    private void stubShifts(LocalDateTime time, List<DutyShift> shifts) {
        when(dutyShiftRepository
                .findByEmployee_IdAndStatusAndDateBetweenOrderByDateAscStartTimeAsc(
                        DOCTOR_ID, DutyStatus.APPROVED, time.toLocalDate(), time.toLocalDate()))
                .thenReturn(shifts);
    }

    private DutyShift approvedShift(LocalDateTime time) {
        DutyShift shift = new DutyShift();
        shift.setId(1L);
        shift.setEmployee(doctor);
        shift.setDate(time.toLocalDate());
        shift.setStartTime(LocalTime.of(9, 0));
        shift.setEndTime(LocalTime.of(12, 0));
        shift.setStatus(DutyStatus.APPROVED);
        return shift;
    }

    private void stubOccupied(LocalDateTime time, boolean occupied) {
        when(appointmentRepository.isSlotOccupied(
                DOCTOR_ID, time, time.plusMinutes(30), AppointmentStatus.CANCELLED))
                .thenReturn(occupied);
    }

    // ---------- Ellenőrző segédmetódusok ----------

    private void assertRejected(Class<? extends Exception> expected, String email,
                                Long doctorId, LocalDateTime time) {
        assertThrows(expected, () -> appointmentService.bookAppointment(email, doctorId, time));
        verify(appointmentRepository, never()).save(any());
    }

    private void assertRejected(LocalDateTime time) {
        assertRejected(IllegalArgumentException.class, PATIENT_EMAIL, DOCTOR_ID, time);
    }

    // ---------- getDepartments ----------

    @Test
    void getDepartmentsVisszaadjaAzOsszesReszleget() {
        List<Department> departments = List.of(mock(Department.class), mock(Department.class));
        when(departmentRepository.findAll()).thenReturn(departments);

        assertEquals(departments, appointmentService.getDepartments());
        verify(departmentRepository).findAll();
    }

    // ---------- getDoctors ----------

    @Test
    void getDoctorsLetezoReszlegnelVisszaadjaAzOrvosokat() {
        List<User> doctors = List.of(mock(User.class));
        when(departmentRepository.existsById(1L)).thenReturn(true);
        when(userRepository.findActiveDoctorsByDepartmentId(1L)).thenReturn(doctors);

        assertEquals(doctors, appointmentService.getDoctors(1L));
    }

    @Test
    void getDoctorsNemLetezoReszlegnelKiveteltDob() {
        when(departmentRepository.existsById(99L)).thenReturn(false);

        assertThrows(EntityNotFoundException.class, () -> appointmentService.getDoctors(99L));
        verify(userRepository, never()).findActiveDoctorsByDepartmentId(anyLong());
    }

    // ---------- bookAppointment: sikeres eset ----------

    @Test
    void bookAppointmentSikeresFoglalas() {
        LocalDateTime start = futureStartTime();
        stubShifts(start, List.of(approvedShift(start)));
        stubOccupied(start, false);

        appointmentService.bookAppointment(PATIENT_EMAIL, DOCTOR_ID, start);

        ArgumentCaptor<Appointment> captor = ArgumentCaptor.forClass(Appointment.class);
        verify(appointmentRepository).save(captor.capture());
        Appointment saved = captor.getValue();

        assertEquals(patient, saved.getPatient());
        assertEquals(doctor, saved.getDoctor());
        assertEquals(room, saved.getRoom());
        assertEquals(start, saved.getStartTime());
        assertEquals(start.plusMinutes(30), saved.getEndTime());
        assertEquals(AppointmentStatus.BOOKED, saved.getStatus());
        assertNotNull(saved.getDutyShift());
    }

    // ---------- bookAppointment: beteg ellenőrzése ----------

    @Test
    void bookAppointmentNemLetezoBetegnelKiveteltDob() {
        when(userRepository.findByEmail("nincs@kip.hu")).thenReturn(Optional.empty());

        assertRejected(EntityNotFoundException.class, "nincs@kip.hu", DOCTOR_ID, futureStartTime());
    }

    @Test
    void bookAppointmentNemMegfeleloBetegJogosultsagnalKiveteltDob() {
        // Az orvos próbál betegként foglalni
        when(userRepository.findByEmail("orvos@kip.hu")).thenReturn(Optional.of(doctor));

        assertRejected(AccessDeniedException.class, "orvos@kip.hu", DOCTOR_ID, futureStartTime());
        verify(userRepository, never()).findById(anyLong());
    }

    // ---------- bookAppointment: orvos ellenőrzése ----------

    @Test
    void bookAppointmentNemLetezoOrvosnalKiveteltDob() {
        when(userRepository.findById(99L)).thenReturn(Optional.empty());

        assertRejected(EntityNotFoundException.class, PATIENT_EMAIL, 99L, futureStartTime());
    }

    @Test
    void bookAppointmentInaktivOrvosnalKiveteltDob() {
        doctor.setActive(false);

        assertRejected(futureStartTime());
    }

    @Test
    void bookAppointmentRendeloNelkulOrvosnalKiveteltDob() {
        doctor.setRoom(null);

        assertRejected(futureStartTime());
    }

    // ---------- bookAppointment: időpont ellenőrzése ----------

    @Test
    void bookAppointmentNullIdopontnalKiveteltDob() {
        assertRejected(null);
    }

    @Test
    void bookAppointmentMultbeliIdopontnalKiveteltDob() {
        assertRejected(LocalDateTime.now().minusDays(1).withSecond(0).withNano(0));
    }

    @Test
    void bookAppointmentNemHarmincPercesIdopontnalKiveteltDob() {
        assertRejected(LocalDate.now().plusDays(2).atTime(10, 15));
    }

    @Test
    void bookAppointmentJovahagyottUgyeletNelkulKiveteltDob() {
        LocalDateTime start = futureStartTime();
        stubShifts(start, List.of());

        assertRejected(start);
    }

    @Test
    void bookAppointmentMarFoglaltIdopontnalKiveteltDob() {
        LocalDateTime start = futureStartTime();
        stubShifts(start, List.of(approvedShift(start)));
        stubOccupied(start, true);

        assertRejected(start);
    }
}