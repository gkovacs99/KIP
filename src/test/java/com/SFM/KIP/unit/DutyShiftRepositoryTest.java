
package com.SFM.KIP.unit;

import com.SFM.KIP.entity.*;
import com.SFM.KIP.repository.DutyShiftRepository;
import com.SFM.KIP.repository.DepartmentRepository;
import com.SFM.KIP.repository.RoleRepository;
import com.SFM.KIP.repository.RoomRepository;
import com.SFM.KIP.repository.UserRepository;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

@DataJpaTest
class DutyShiftRepositoryTest {

    @Autowired
    private DutyShiftRepository dutyShiftRepository;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private RoleRepository roleRepository;

    @Autowired
    private DepartmentRepository departmentRepository;

    @Autowired
    private RoomRepository roomRepository;

    private User doctor;
    private User secondDoctor;
    private User nurse;

    private LocalDate today;

    @BeforeEach
    void setUp() {
        today = LocalDate.now();

        // Szerepkörök
        Role doctorRole = createRole("DOCTOR", 3);
        Role nurseRole = createRole("NURSE", 2);

        // Részleg
        Department department = new Department();
        department.setName("Belgyógyászat");
        department = departmentRepository.save(department);

        // Rendelő
        Room room = new Room();
        room.setName("101-es rendelő");
        room.setDepartment(department);
        room = roomRepository.save(room);

        // Orvosok és ápoló
        doctor = createUser(
                "Anna Doctor",
                "anna@kip.hu",
                doctorRole,
                room,
                department
        );

        secondDoctor = createUser(
                "Bela Doctor",
                "bela@kip.hu",
                doctorRole,
                room,
                department
        );

        nurse = createUser(
                "Eva Nurse",
                "eva@kip.hu",
                nurseRole,
                room,
                department
        );

        // Tesztügyeletek
        createShift(doctor, nurse, today.plusDays(2),
                LocalTime.of(9, 0), LocalTime.of(12, 0),
                DutyStatus.APPROVED);

        createShift(doctor, nurse, today.plusDays(1),
                LocalTime.of(13, 0), LocalTime.of(16, 0),
                DutyStatus.PENDING);

        createShift(doctor, nurse, today.plusDays(3),
                LocalTime.of(8, 0), LocalTime.of(12, 0),
                DutyStatus.APPROVED);

        createShift(secondDoctor, nurse, today.plusDays(1),
                LocalTime.of(10, 0), LocalTime.of(14, 0),
                DutyStatus.APPROVED);
    }

    // -------------------------------------------------
    // Segédmetódusok
    // -------------------------------------------------

    private Role createRole(String name, int level) {
        Role role = new Role();
        role.setName(name);
        role.setLevel(level);
        role.setDescription(name + " szerepkör");

        return roleRepository.save(role);
    }

    private User createUser(
            String name,
            String email,
            Role role,
            Room room,
            Department department
    ) {
        User user = new User();

        user.setName(name);
        user.setEmail(email);
        user.setPassword("testPassword123");
        user.setPhone("+36301234567");
        user.setBirthDate(LocalDate.of(1980, 1, 1));
        user.setActive(true);
        user.setRole(role);
        user.setRoom(room);
        user.setDepartment(department);

        return userRepository.saveAndFlush(user);
    }

    private DutyShift createShift(
            User employee,
            User nurse,
            LocalDate date,
            LocalTime start,
            LocalTime end,
            DutyStatus status
    ) {
        DutyShift shift = new DutyShift();

        shift.setEmployee(employee);
        shift.setNurse(nurse);
        shift.setCreatedBy(employee);
        shift.setDate(date);
        shift.setStartTime(start);
        shift.setEndTime(end);
        shift.setMandatory(false);
        shift.setStatus(status);

        return dutyShiftRepository.saveAndFlush(shift);
    }

    // -------------------------------------------------
    // findByEmployeeAndStatusOrderByDateAsc
    // -------------------------------------------------

    @Test
    void findByEmployeeAndStatusOrderByDateAsc_returnsApprovedShiftsInDateOrder() {

        List<DutyShift> result =
                dutyShiftRepository.findByEmployeeAndStatusOrderByDateAsc(
                        doctor,
                        DutyStatus.APPROVED
                );

        assertThat(result).hasSize(2);

        assertThat(result)
                .extracting(DutyShift::getDate)
                .containsExactly(
                        today.plusDays(2),
                        today.plusDays(3)
                );
    }

    @Test
    void findByEmployeeAndStatusOrderByDateAsc_noMatchingStatus_returnsEmptyList() {

        List<DutyShift> result =
                dutyShiftRepository.findByEmployeeAndStatusOrderByDateAsc(
                        doctor,
                        DutyStatus.REJECTED
                );

        assertThat(result).isEmpty();
    }

    // -------------------------------------------------
    // findAllByStatusOrderByDateAscStartTimeAsc
    // -------------------------------------------------

    @Test
    void findAllByStatusOrderByDateAscStartTimeAsc_returnsMatchingShiftsInOrder() {

        List<DutyShift> result =
                dutyShiftRepository.findAllByStatusOrderByDateAscStartTimeAsc(
                        DutyStatus.APPROVED
                );

        assertThat(result).hasSize(3);

        assertThat(result)
                .extracting(DutyShift::getDate)
                .containsExactly(
                        today.plusDays(1),
                        today.plusDays(2),
                        today.plusDays(3)
                );
    }

    @Test
    void findAllByStatusOrderByDateAscStartTimeAsc_noMatchingStatus_returnsEmptyList() {

        List<DutyShift> result =
                dutyShiftRepository.findAllByStatusOrderByDateAscStartTimeAsc(
                        DutyStatus.REJECTED
                );

        assertThat(result).isEmpty();
    }

    // -------------------------------------------------
    // findAllByEmployee_IdOrderByDateAscStartTimeAsc
    // -------------------------------------------------

    @Test
    void findAllByEmployeeIdOrderByDateAscStartTimeAsc_returnsOnlyEmployeeShifts() {

        List<DutyShift> result =
                dutyShiftRepository.findAllByEmployee_IdOrderByDateAscStartTimeAsc(
                        doctor.getId()
                );

        assertThat(result).hasSize(3);

        assertThat(result)
                .allSatisfy(shift ->
                        assertThat(shift.getEmployee().getId())
                                .isEqualTo(doctor.getId())
                );

        assertThat(result)
                .extracting(DutyShift::getDate)
                .containsExactly(
                        today.plusDays(1),
                        today.plusDays(2),
                        today.plusDays(3)
                );
    }

    @Test
    void findAllByEmployeeIdOrderByDateAscStartTimeAsc_unknownEmployee_returnsEmptyList() {

        List<DutyShift> result =
                dutyShiftRepository.findAllByEmployee_IdOrderByDateAscStartTimeAsc(
                        -1L
                );

        assertThat(result).isEmpty();
    }

    // -------------------------------------------------
    // findAllByNurse_IdOrderByDateAscStartTimeAsc
    // -------------------------------------------------

    @Test
    void findAllByNurseIdOrderByDateAscStartTimeAsc_returnsNurseShifts() {

        List<DutyShift> result =
                dutyShiftRepository.findAllByNurse_IdOrderByDateAscStartTimeAsc(
                        nurse.getId()
                );

        assertThat(result).hasSize(4);

        assertThat(result)
                .allSatisfy(shift ->
                        assertThat(shift.getNurse().getId())
                                .isEqualTo(nurse.getId())
                );
    }

    @Test
    void findAllByNurseIdOrderByDateAscStartTimeAsc_unknownNurse_returnsEmptyList() {

        List<DutyShift> result =
                dutyShiftRepository.findAllByNurse_IdOrderByDateAscStartTimeAsc(
                        -1L
                );

        assertThat(result).isEmpty();
    }

    // -------------------------------------------------
    // findByEmployee_IdAndStatusAndDateBetweenOrderByDateAscStartTimeAsc
    // -------------------------------------------------

    @Test
    void findByEmployeeIdAndStatusAndDateBetween_returnsShiftsWithinDateRange() {

        List<DutyShift> result =
                dutyShiftRepository
                        .findByEmployee_IdAndStatusAndDateBetweenOrderByDateAscStartTimeAsc(
                                doctor.getId(),
                                DutyStatus.APPROVED,
                                today.plusDays(2),
                                today.plusDays(3)
                        );

        assertThat(result).hasSize(2);

        assertThat(result)
                .extracting(DutyShift::getDate)
                .containsExactly(
                        today.plusDays(2),
                        today.plusDays(3)
                );
    }

    @Test
    void findByEmployeeIdAndStatusAndDateBetween_excludesOtherEmployeeAndStatus() {

        List<DutyShift> result =
                dutyShiftRepository
                        .findByEmployee_IdAndStatusAndDateBetweenOrderByDateAscStartTimeAsc(
                                doctor.getId(),
                                DutyStatus.APPROVED,
                                today,
                                today.plusDays(5)
                        );

        assertThat(result).hasSize(2);

        assertThat(result).allSatisfy(shift -> {
            assertThat(shift.getEmployee().getId())
                    .isEqualTo(doctor.getId());

            assertThat(shift.getStatus())
                    .isEqualTo(DutyStatus.APPROVED);
        });
    }
}
