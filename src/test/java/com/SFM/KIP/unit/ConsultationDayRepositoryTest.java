
package com.SFM.KIP.unit;

import com.SFM.KIP.entity.*;
import com.SFM.KIP.repository.ConsultationDayRepository;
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
class ConsultationDayRepositoryTest {

    @Autowired
    private ConsultationDayRepository consultationDayRepository;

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

    private Room room;
    private LocalDate today;

    @BeforeEach
    void setUp() {
        today = LocalDate.now();

        Role doctorRole = new Role();
        doctorRole.setName("DOCTOR");
        doctorRole.setLevel(3);
        doctorRole.setDescription("Orvos");
        doctorRole = roleRepository.save(doctorRole);

        Department department = new Department();
        department.setName("Belgyógyászat");
        department = departmentRepository.save(department);

        room = new Room();
        room.setName("101-es rendelő");
        room.setDepartment(department);
        room = roomRepository.save(room);

        doctor = createDoctor(
                "Anna Doctor",
                "anna@kip.hu",
                doctorRole,
                room,
                department
        );

        secondDoctor = createDoctor(
                "Bela Doctor",
                "bela@kip.hu",
                doctorRole,
                room,
                department
        );

        createConsultationDay(
                doctor,
                room,
                today.plusDays(2),
                LocalTime.of(9, 0),
                LocalTime.of(12, 0)
        );

        createConsultationDay(
                doctor,
                room,
                today.plusDays(1),
                LocalTime.of(13, 0),
                LocalTime.of(16, 0)
        );

        createConsultationDay(
                doctor,
                null,
                today.plusDays(3),
                LocalTime.of(8, 0),
                LocalTime.of(12, 0)
        );

        createConsultationDay(
                secondDoctor,
                room,
                today.plusDays(2),
                LocalTime.of(8, 0),
                LocalTime.of(10, 0)
        );

        createConsultationDay(
                doctor,
                room,
                today.minusDays(1),
                LocalTime.of(8, 0),
                LocalTime.of(10, 0)
        );
    }

    private User createDoctor(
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

    private ConsultationDay createConsultationDay(
            User doctor,
            Room room,
            LocalDate date,
            LocalTime startTime,
            LocalTime endTime
    ) {
        ConsultationDay day = new ConsultationDay();

        day.setDoctor(doctor);
        day.setRoom(room);
        day.setDate(date);
        day.setStartTime(startTime);
        day.setEndTime(endTime);
        day.setCreatedBy(doctor);

        return consultationDayRepository.saveAndFlush(day);
    }

    // -------------------------------------------------
    // findByDoctorAndDateGreaterThanEqualOrderByDateAsc
    // -------------------------------------------------

    @Test
    void findByDoctorAndDateGreaterThanEqualOrderByDateAsc_returnsDoctorsFutureDays() {

        List<ConsultationDay> result =
                consultationDayRepository
                        .findByDoctorAndDateGreaterThanEqualOrderByDateAsc(
                                doctor,
                                today
                        );

        assertThat(result).hasSize(3);

        assertThat(result)
                .extracting(ConsultationDay::getDate)
                .containsExactly(
                        today.plusDays(1),
                        today.plusDays(2),
                        today.plusDays(3)
                );
    }

    @Test
    void findByDoctorAndDateGreaterThanEqualOrderByDateAsc_otherDoctor_returnsEmptyList() {

        User unknownDoctor = new User();
        unknownDoctor.setId(-1L);

        List<ConsultationDay> result =
                consultationDayRepository
                        .findByDoctorAndDateGreaterThanEqualOrderByDateAsc(
                                unknownDoctor,
                                today
                        );

        assertThat(result).isEmpty();
    }

    // -------------------------------------------------
    // findByRoomIsNullAndDateGreaterThanEqualOrderByDateAsc
    // -------------------------------------------------

    @Test
    void findByRoomIsNullAndDateGreaterThanEqualOrderByDateAsc_returnsDaysWithoutRoom() {

        List<ConsultationDay> result =
                consultationDayRepository
                        .findByRoomIsNullAndDateGreaterThanEqualOrderByDateAsc(
                                today
                        );

        assertThat(result).hasSize(1);

        assertThat(result.get(0).getRoom()).isNull();
        assertThat(result.get(0).getDate()).isEqualTo(today.plusDays(3));
    }

    @Test
    void findByRoomIsNullAndDateGreaterThanEqualOrderByDateAsc_noMatchingDays_returnsEmptyList() {

        List<ConsultationDay> result =
                consultationDayRepository
                        .findByRoomIsNullAndDateGreaterThanEqualOrderByDateAsc(
                                today.plusDays(10)
                        );

        assertThat(result).isEmpty();
    }

    // -------------------------------------------------
    // findAvailableConsultationDays
    // -------------------------------------------------

    @Test
    void findAvailableConsultationDays_returnsOnlyDoctorsDaysWithRoomWithinDateRange() {

        List<ConsultationDay> result =
                consultationDayRepository.findAvailableConsultationDays(
                        doctor.getId(),
                        today,
                        today.plusDays(5)
                );

        assertThat(result).hasSize(2);

        assertThat(result)
                .extracting(ConsultationDay::getDate)
                .containsExactly(
                        today.plusDays(1),
                        today.plusDays(2)
                );

        assertThat(result)
                .allSatisfy(day -> {
                    assertThat(day.getDoctor().getId())
                            .isEqualTo(doctor.getId());

                    assertThat(day.getRoom()).isNotNull();
                });
    }

    @Test
    void findAvailableConsultationDays_excludesDaysOutsideDateRange() {

        List<ConsultationDay> result =
                consultationDayRepository.findAvailableConsultationDays(
                        doctor.getId(),
                        today.plusDays(2),
                        today.plusDays(2)
                );

        assertThat(result).hasSize(1);
        assertThat(result.get(0).getDate())
                .isEqualTo(today.plusDays(2));
    }

    @Test
    void findAvailableConsultationDays_unknownDoctor_returnsEmptyList() {

        List<ConsultationDay> result =
                consultationDayRepository.findAvailableConsultationDays(
                        -1L,
                        today,
                        today.plusDays(10)
                );

        assertThat(result).isEmpty();
    }
}
