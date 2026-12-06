
package com.SFM.KIP.unit;

import com.SFM.KIP.entity.Department;
import com.SFM.KIP.entity.Role;
import com.SFM.KIP.entity.Room;
import com.SFM.KIP.entity.Specialization;
import com.SFM.KIP.entity.User;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import com.SFM.KIP.repository.UserRepository;
import com.SFM.KIP.repository.RoleRepository;
import com.SFM.KIP.repository.DepartmentRepository;
import com.SFM.KIP.repository.SpecializationRepository;
import com.SFM.KIP.repository.RoomRepository;

import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

@DataJpaTest
class UserRepositoryTest {

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private RoleRepository roleRepository;

    @Autowired
    private DepartmentRepository departmentRepository;

    @Autowired
    private SpecializationRepository specializationRepository;

    @Autowired
    private RoomRepository roomRepository;

    private Role doctorRole;
    private Role nurseRole;
    private Role userRole;

    private Department cardiology;
    private Department neurology;

    private Specialization cardioSpecialization;
    private Specialization neuroSpecialization;

    private Room cardioRoom;
    private Room neuroRoom;

    private User annaDoctor;
    private User belaDoctor;
    private User zoltanDoctor;
    private User csabaInactiveDoctor;

    private User evaNurse;

    private User adamPatient;
    private User boriPatient;
    private User doraInactivePatient;

    @BeforeEach
    void setUp() {

        // Szerepkörök
        doctorRole = createRole("DOCTOR", 3);
        nurseRole = createRole("NURSE", 2);
        userRole = createRole("USER", 1);

        // Részlegek
        cardiology = new Department();
        cardiology.setName("Kardiológia");
        cardiology = departmentRepository.save(cardiology);

        neurology = new Department();
        neurology.setName("Neurológia");
        neurology = departmentRepository.save(neurology);

        // Szakirányok
        cardioSpecialization = new Specialization();
        cardioSpecialization.setName("Kardiológia");
        cardioSpecialization.setDescription("Szívbetegségek");
        cardioSpecialization =
                specializationRepository.save(cardioSpecialization);

        neuroSpecialization = new Specialization();
        neuroSpecialization.setName("Neurológia");
        neuroSpecialization.setDescription("Idegrendszeri betegségek");
        neuroSpecialization =
                specializationRepository.save(neuroSpecialization);

        // Rendelők
        cardioRoom = new Room();
        cardioRoom.setName("Kardiológiai rendelő");
        cardioRoom.setDepartment(cardiology);
        cardioRoom = roomRepository.save(cardioRoom);

        neuroRoom = new Room();
        neuroRoom.setName("Neurológiai rendelő");
        neuroRoom.setDepartment(neurology);
        neuroRoom = roomRepository.save(neuroRoom);

        // Orvosok
        annaDoctor = createUser(
                "Anna Doctor",
                "anna.alfa@kip.hu",
                doctorRole,
                true,
                cardiology,
                cardioRoom,
                cardioSpecialization,
                null
        );

        belaDoctor = createUser(
                "Bela Doctor",
                "bela.beta@kip.hu",
                doctorRole,
                true,
                cardiology,
                cardioRoom,
                neuroSpecialization,
                null
        );

        zoltanDoctor = createUser(
                "Zoltan Doctor",
                "zoltan.beta@kip.hu",
                doctorRole,
                true,
                neurology,
                neuroRoom,
                neuroSpecialization,
                null
        );

        csabaInactiveDoctor = createUser(
                "Csaba Doctor",
                "csaba.beta@kip.hu",
                doctorRole,
                false,
                cardiology,
                cardioRoom,
                cardioSpecialization,
                null
        );

        // Ápoló
        evaNurse = createUser(
                "Eva Nurse",
                "eva.beta@kip.hu",
                nurseRole,
                true,
                neurology,
                neuroRoom,
                neuroSpecialization,
                null
        );

        // Betegek
        adamPatient = createUser(
                "Adam Patient",
                "adam.alfa@kip.hu",
                userRole,
                true,
                cardiology,
                cardioRoom,
                cardioSpecialization,
                annaDoctor
        );

        boriPatient = createUser(
                "Bori Patient",
                "bori.beta@kip.hu",
                userRole,
                true,
                neurology,
                neuroRoom,
                neuroSpecialization,
                belaDoctor
        );

        doraInactivePatient = createUser(
                "Dora Patient",
                "dora.beta@kip.hu",
                userRole,
                false,
                cardiology,
                cardioRoom,
                cardioSpecialization,
                annaDoctor
        );
    }

    // -------------------------------------------------
    // Segédmetódusok
    // -------------------------------------------------

    private Role createRole(String name, int level) {
        Role role = new Role();
        role.setName(name);
        role.setDescription(name + " szerepkör");
        role.setLevel(level);

        return roleRepository.save(role);
    }

    private User createUser(
            String name,
            String email,
            Role role,
            boolean active,
            Department department,
            Room room,
            Specialization specialization,
            User assignedDoctor
    ) {
        User user = new User();

        user.setName(name);
        user.setEmail(email);
        user.setPassword("testPassword123");
        user.setPhone("+36301234567");
        user.setBirthDate(LocalDate.of(1980, 1, 1));
        user.setActive(active);

        user.setRole(role);
        user.setDepartment(department);
        user.setRoom(room);
        user.setSpecialization(specialization);
        user.setAssignedDoctor(assignedDoctor);

        return userRepository.saveAndFlush(user);
    }

    // -------------------------------------------------
    // findByEmail()
    // -------------------------------------------------

    @Test
    void findByEmail_existingEmail_returnsUser() {

        var result = userRepository.findByEmail("anna.alfa@kip.hu");

        assertThat(result).isPresent();
        assertThat(result.get().getName()).isEqualTo("Anna Doctor");
    }

    @Test
    void findByEmail_nonExistingEmail_returnsEmpty() {

        var result = userRepository.findByEmail("missing@kip.hu");

        assertThat(result).isEmpty();
    }

    // -------------------------------------------------
    // existsByEmail()
    // -------------------------------------------------

    @Test
    void existsByEmail_existingEmail_returnsTrue() {

        assertThat(userRepository.existsByEmail("anna.alfa@kip.hu"))
                .isTrue();
    }

    @Test
    void existsByEmail_nonExistingEmail_returnsFalse() {

        assertThat(userRepository.existsByEmail("missing@kip.hu"))
                .isFalse();
    }

    // -------------------------------------------------
    // findByRole_NameAndActiveTrue()
    // -------------------------------------------------

    @Test
    void findByRoleNameAndActiveTrue_returnsOnlyActiveDoctors() {

        List<User> result =
                userRepository.findByRole_NameAndActiveTrue("DOCTOR");

        assertThat(result)
                .extracting(User::getName)
                .containsExactlyInAnyOrder(
                        "Anna Doctor",
                        "Bela Doctor",
                        "Zoltan Doctor"
                );
    }

    // -------------------------------------------------
    // findBySpecializationAndActiveTrue()
    // -------------------------------------------------

    @Test
    void findBySpecializationAndActiveTrue_returnsActiveUsersWithSpecialization() {

        List<User> result =
                userRepository.findBySpecializationAndActiveTrue(
                        cardioSpecialization
                );

        assertThat(result)
                .extracting(User::getName)
                .containsExactlyInAnyOrder(
                        "Anna Doctor",
                        "Adam Patient"
                );
    }

    // -------------------------------------------------
    // findByRole_NameAndNameContainingIgnoreCaseAndActiveTrue()
    // -------------------------------------------------

    @Test
    void findByRoleNameAndNameContainingIgnoreCaseAndActiveTrue_returnsMatchingUsers() {

        List<User> result =
                userRepository
                        .findByRole_NameAndNameContainingIgnoreCaseAndActiveTrue(
                                "DOCTOR",
                                "aNn"
                        );

        assertThat(result)
                .extracting(User::getName)
                .containsExactly("Anna Doctor");
    }

    // -------------------------------------------------
    // findByAssignedDoctor()
    // -------------------------------------------------

    @Test
    void findByAssignedDoctor_returnsAssignedPatients() {

        List<User> result =
                userRepository.findByAssignedDoctor(annaDoctor);

        assertThat(result)
                .extracting(User::getName)
                .containsExactlyInAnyOrder(
                        "Adam Patient",
                        "Dora Patient"
                );
    }

    // -------------------------------------------------
    // findAllByRole_Name()
    // -------------------------------------------------

    @Test
    void findAllByRoleName_returnsUsersWithGivenRole() {

        List<User> result =
                userRepository.findAllByRole_Name("USER");

        assertThat(result)
                .extracting(User::getName)
                .containsExactlyInAnyOrder(
                        "Adam Patient",
                        "Bori Patient",
                        "Dora Patient"
                );
    }

    // -------------------------------------------------
    // findAllByOrderByNameAsc()
    // -------------------------------------------------

    @Test
    void findAllByOrderByNameAsc_returnsUsersInAlphabeticalOrder() {

        List<User> result =
                userRepository.findAllByOrderByNameAsc();

        assertThat(result)
                .extracting(User::getName)
                .containsExactly(
                        "Adam Patient",
                        "Anna Doctor",
                        "Bela Doctor",
                        "Bori Patient",
                        "Csaba Doctor",
                        "Dora Patient",
                        "Eva Nurse",
                        "Zoltan Doctor"
                );
    }

    // -------------------------------------------------
    // findByActiveTrueOrderByNameAsc()
    // -------------------------------------------------

    @Test
    void findByActiveTrueOrderByNameAsc_returnsOnlyActiveUsersInOrder() {

        List<User> result =
                userRepository.findByActiveTrueOrderByNameAsc();

        assertThat(result)
                .extracting(User::getName)
                .containsExactly(
                        "Adam Patient",
                        "Anna Doctor",
                        "Bela Doctor",
                        "Bori Patient",
                        "Eva Nurse",
                        "Zoltan Doctor"
                );
    }

    // -------------------------------------------------
    // existsBySpecialization_Id()
    // -------------------------------------------------

    @Test
    void existsBySpecializationId_existingSpecialization_returnsTrue() {

        assertThat(
                userRepository.existsBySpecialization_Id(
                        cardioSpecialization.getId()
                )
        ).isTrue();
    }

    @Test
    void existsBySpecializationId_nonExistingSpecialization_returnsFalse() {

        assertThat(
                userRepository.existsBySpecialization_Id(-1L)
        ).isFalse();
    }

    // -------------------------------------------------
    // findByEmailContainingIgnoreCaseOrderByNameAsc()
    // -------------------------------------------------

    @Test
    void findByEmailContainingIgnoreCaseOrderByNameAsc_returnsMatchingEmails() {

        List<User> result =
                userRepository
                        .findByEmailContainingIgnoreCaseOrderByNameAsc(
                                "ALFA"
                        );

        assertThat(result)
                .extracting(User::getName)
                .containsExactly(
                        "Adam Patient",
                        "Anna Doctor"
                );
    }

    // -------------------------------------------------
    // findActiveDoctorsByDepartmentId()
    // -------------------------------------------------

    @Test
    void findActiveDoctorsByDepartmentId_returnsOnlyActiveDoctorsOfDepartment() {

        List<User> result =
                userRepository.findActiveDoctorsByDepartmentId(
                        cardiology.getId()
                );

        assertThat(result)
                .extracting(User::getName)
                .containsExactly(
                        "Anna Doctor",
                        "Bela Doctor"
                );

        assertThat(result)
                .allSatisfy(user -> {
                    assertThat(user.isActive()).isTrue();
                    assertThat(user.getRole().getName())
                            .isEqualTo("DOCTOR");
                    assertThat(user.getDepartment().getId())
                            .isEqualTo(cardiology.getId());
                });
    }

    @Test
    void findActiveDoctorsByDepartmentId_otherDepartment_returnsEmptyList() {

        List<User> result =
                userRepository.findActiveDoctorsByDepartmentId(-1L);

        assertThat(result).isEmpty();
    }
}
