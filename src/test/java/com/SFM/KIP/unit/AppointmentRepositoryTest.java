package com.SFM.KIP.unit;

import com.SFM.KIP.entity.*;
import com.SFM.KIP.repository.*;
import jakarta.persistence.EntityNotFoundException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.security.access.AccessDeniedException;
import com.SFM.KIP.service.AppointmentService;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/** Valódi (memóriabeli H2) adatbázison futó teszt, mockok nélkül. Minden teszt végén visszagördül. */
@DataJpaTest
@Import(AppointmentService.class)
class AppointmentRepositoryTest {

    private static final String PATIENT_EMAIL = "beteg@kip.hu";
    private static final String DOCTOR_EMAIL = "orvos@kip.hu";

    @Autowired private AppointmentService appointmentService;

    @Autowired private AppointmentRepository appointmentRepository;
    @Autowired private DutyShiftRepository dutyShiftRepository;
    @Autowired private UserRepository userRepository;
    @Autowired private DepartmentRepository departmentRepository;
    @Autowired private RoomRepository roomRepository;
    @Autowired private RoleRepository roleRepository;

    private Role userRole;
    private Role doctorRole;
    private Department department;
    private Room room;
    private User patient;
    private User doctor;

    // ---------- Előkészítés ----------

    /** Minden teszt előtt: egy beteg, egy aktív orvos rendelővel és részleggel. */
    @BeforeEach
    void prepareData() {
        userRole = saveRole("USER", 1);
        doctorRole = saveRole("DOCTOR", 3);

        department = new Department();
        department.setName("Belgyógyászat");
        department = departmentRepository.save(department);

        room = new Room();
        room.setName("101-es rendelő");
        room.setDepartment(department);
        room = roomRepository.save(room);

        patient = saveUser("Beteg Béla", PATIENT_EMAIL, "+36301111111", userRole);

        doctor = new User();
        doctor.setName("Orvos Olivér");
        doctor.setEmail(DOCTOR_EMAIL);
        doctor.setPassword("nem-szamit");
        doctor.setPhone("+36302222222");
        doctor.setRole(doctorRole);
        doctor.setActive(true);
        doctor.setRoom(room);
        doctor.setDepartment(department);
        doctor = userRepository.save(doctor);
    }

    private Role saveRole(String name, int level) {
        Role role = new Role();
        role.setName(name);
        role.setLevel(level);
        return roleRepository.save(role);
    }

    private User saveUser(String name, String email, String phone, Role role) {
        User user = new User();
        user.setName(name);
        user.setEmail(email);
        user.setPassword("nem-szamit");
        user.setPhone(phone);
        user.setRole(role);
        user.setActive(true);
        return userRepository.save(user);
    }

    private LocalDateTime futureStartTime() {
        return LocalDate.now().plusDays(2).atTime(10, 0);
    }

    /** Jóváhagyott 9:00-12:00 ügyelet az orvosnak a megadott napra. */
    private void saveApprovedShift(LocalDateTime time) {
        DutyShift shift = new DutyShift();
        shift.setEmployee(doctor);
        shift.setCreatedBy(doctor);
        shift.setDate(time.toLocalDate());
        shift.setStartTime(LocalTime.of(9, 0));
        shift.setEndTime(LocalTime.of(12, 0));
        shift.setMandatory(false);
        shift.setStatus(DutyStatus.APPROVED);
        dutyShiftRepository.save(shift);
    }

    // ---------- Ellenőrző segédmetódusok ----------

    private void assertRejected(Class<? extends Exception> expected, String email,
                                Long doctorId, LocalDateTime time) {
        assertThrows(expected, () -> appointmentService.bookAppointment(email, doctorId, time));
        assertEquals(0, appointmentRepository.count(), "Nem szabadott időpontot menteni");
    }

    private void assertRejected(LocalDateTime time) {
        assertRejected(IllegalArgumentException.class, PATIENT_EMAIL, doctor.getId(), time);
    }

    // ---------- getDepartments ----------

    @Test
    void getDepartmentsVisszaadjaAzOsszesReszleget() {
        Department surgery = new Department();
        surgery.setName("Sebészet");
        departmentRepository.save(surgery);

        List<Department> result = appointmentService.getDepartments();

        assertEquals(2, result.size());
        assertTrue(result.stream().anyMatch(d -> d.getName().equals("Belgyógyászat")));
        assertTrue(result.stream().anyMatch(d -> d.getName().equals("Sebészet")));
    }

    // ---------- getDoctors ----------

    @Test
    void getDoctorsLetezoReszlegnelVisszaadjaAzAktivOrvosokat() {
        List<User> result = appointmentService.getDoctors(department.getId());

        assertEquals(1, result.size());
        assertEquals(doctor.getId(), result.get(0).getId());
    }

    @Test
    void getDoctorsNemLetezoReszlegnelKiveteltDob() {
        assertThrows(EntityNotFoundException.class, () -> appointmentService.getDoctors(99_999L));
    }

    // ---------- bookAppointment: sikeres eset ----------

    @Test
    void bookAppointmentSikeresFoglalas() {
        LocalDateTime start = futureStartTime();
        saveApprovedShift(start);

        appointmentService.bookAppointment(PATIENT_EMAIL, doctor.getId(), start);

        List<Appointment> saved = appointmentRepository.findAll();
        assertEquals(1, saved.size());

        Appointment appointment = saved.get(0);
        assertEquals(patient.getId(), appointment.getPatient().getId());
        assertEquals(doctor.getId(), appointment.getDoctor().getId());
        assertEquals(room.getId(), appointment.getRoom().getId());
        assertEquals(start, appointment.getStartTime());
        assertEquals(start.plusMinutes(30), appointment.getEndTime());
        assertEquals(AppointmentStatus.BOOKED, appointment.getStatus());
        assertNotNull(appointment.getDutyShift());
    }

    // ---------- bookAppointment: beteg ellenőrzése ----------

    @Test
    void bookAppointmentNemLetezoBetegnelKiveteltDob() {
        assertRejected(EntityNotFoundException.class, "nincs@kip.hu", doctor.getId(), futureStartTime());
    }

    @Test
    void bookAppointmentNemMegfeleloBetegJogosultsagnalKiveteltDob() {
        // Az orvos próbál betegként foglalni
        assertRejected(AccessDeniedException.class, DOCTOR_EMAIL, doctor.getId(), futureStartTime());
    }

    // ---------- bookAppointment: orvos ellenőrzése ----------

    @Test
    void bookAppointmentNemLetezoOrvosnalKiveteltDob() {
        assertRejected(EntityNotFoundException.class, PATIENT_EMAIL, 99_999L, futureStartTime());
    }

    @Test
    void bookAppointmentInaktivOrvosnalKiveteltDob() {
        LocalDateTime start = futureStartTime();
        saveApprovedShift(start);
        doctor.setActive(false);
        userRepository.save(doctor);

        assertRejected(start);
    }

    @Test
    void bookAppointmentRendeloNelkulOrvosnalKiveteltDob() {
        LocalDateTime start = futureStartTime();
        saveApprovedShift(start);
        doctor.setRoom(null);
        userRepository.save(doctor);

        assertRejected(start);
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
        assertRejected(futureStartTime()); // nincs ügyelet felvéve
    }

    @Test
    void bookAppointmentMarFoglaltIdopontnalKiveteltDob() {
        LocalDateTime start = futureStartTime();
        saveApprovedShift(start);

        appointmentService.bookAppointment(PATIENT_EMAIL, doctor.getId(), start); // első foglalás sikeres

        // Ugyanarra az időpontra másodszor már nem lehet
        assertThrows(IllegalArgumentException.class,
                () -> appointmentService.bookAppointment(PATIENT_EMAIL, doctor.getId(), start));
        assertEquals(1, appointmentRepository.count());
    }
}