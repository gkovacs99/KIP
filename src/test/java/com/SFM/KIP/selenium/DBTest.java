package com.SFM.KIP.selenium;

import com.SFM.KIP.KipApplication;
import org.junit.jupiter.api.*;
import org.openqa.selenium.By;
import org.openqa.selenium.WebDriver;
import org.openqa.selenium.WebElement;
import org.openqa.selenium.chrome.ChromeDriver;
import org.openqa.selenium.edge.EdgeDriver;
import org.openqa.selenium.edge.EdgeOptions;
import org.openqa.selenium.support.ui.ExpectedConditions;
import org.openqa.selenium.support.ui.WebDriverWait;
import org.springframework.boot.SpringApplication;
import org.springframework.context.ConfigurableApplicationContext;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.time.Duration;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class DBTest {

    private static final String REGISTER_URL = "http://localhost:8080/register";

    /** Külön tesztadatbázis, hogy ne ütközzön a fejlesztői app adatbázisával. */
    private static final String DB_URL = "jdbc:h2:file:./data/kip-test;AUTO_SERVER=TRUE";
    private static final String DB_USER = "sa";
    private static final String DB_PASSWORD = "";

    private static final String TEST_PASSWORD = "TesztJelszo123!";

    private static final int TEST_DELAY = 300;

    private record TestUser(String name, String email, String phone) {
        static TestUser of(String name, String phone) {
            String email = "selenium_" + UUID.randomUUID().toString().substring(0, 8) + "@gmail.com";
            return new TestUser(name, email, phone);
        }
    }

    private ConfigurableApplicationContext app;
    private WebDriver driver;
    private WebDriverWait wait;

    @BeforeAll
    void startAppAndBrowser() {
        SpringApplication application = new SpringApplication(KipApplication.class);
        application.setAdditionalProfiles("dev");
        app = application.run(
                "--server.port=8080",
                "--spring.datasource.url=" + DB_URL,
                "--spring.datasource.username=" + DB_USER,
                "--spring.datasource.password=" + DB_PASSWORD,
                "--spring.datasource.driver-class-name=org.h2.Driver");
        System.out.println("A KIP alkalmazás sikeresen elindult!");

        driver = new EdgeDriver();
        wait = new WebDriverWait(driver, Duration.ofSeconds(15));
        driver.manage().window().maximize();
        lassitas();
    }

    @AfterAll
    void stopBrowserAndApp() {
        try {
            if (driver != null) {
                driver.quit();
            }
        } finally {
            if (app != null) {
                app.close();
            }
        }
    }

    @Test
    void FelhasznaloRegisztraciojaEsAdatbazisEllenorzese() throws Exception {
        List<TestUser> users = List.of(
                TestUser.of("Teszt Elek", "+36301111111"),
                TestUser.of("Teszt Anna", "+36302222222"),
                TestUser.of("Teszt Béla", "+36304444444"),
                TestUser.of("Teszt Céla", "+36305555555"),
                TestUser.of("Teszt Déla", "+36306666666"),
                TestUser.of("Teszt Féla", "+36307777777"),
                TestUser.of("Teszt Géla", "+36308888888"),
                TestUser.of("Teszt Héla", "+36309999999"),
                TestUser.of("Teszt Jéla", "+36300000000"),
                TestUser.of("Teszt Kéla", "+36301234567"));

        users.forEach(this::register);

        verifyInDatabase(users);
    }


    private void register(TestUser user) {
        driver.get(REGISTER_URL);
        wait.until(ExpectedConditions.visibilityOfElementLocated(By.name("name")));
        lassitas();

        type("name", user.name());
        type("email", user.email());
        type("phone", user.phone());
        type("password", TEST_PASSWORD);
        type("confirmPassword", TEST_PASSWORD);

        driver.findElement(By.cssSelector("button[type='submit']")).click();

        wait.until(ExpectedConditions.urlContains("/login"));
        WebElement success = wait.until(ExpectedConditions
                .visibilityOfElementLocated(By.cssSelector(".alert-success")));
        assertTrue(success.isDisplayed(), "Nem jelent meg a sikeres regisztráció üzenete: " + user.email());
        System.out.println("Sikeres regisztráció: " + user.email());
        lassitas();
    }

    private void verifyInDatabase(List<TestUser> users) throws Exception {
        String sql = """
            SELECT u.ID, u.NAME, u.EMAIL, u.PHONE, u.PASSWORD, u.ACTIVE, r.NAME AS ROLE
            FROM USERS u
            JOIN ROLES r ON u.ROLE_ID = r.ID
            WHERE u.EMAIL = ?
            """;

        System.out.println("\n========== ADATBÁZIS ELLENŐRZÉS ==========");

        try (Connection connection = DriverManager.getConnection(DB_URL, DB_USER, DB_PASSWORD);
             PreparedStatement statement = connection.prepareStatement(sql)) {

            for (TestUser user : users) {
                statement.setString(1, user.email());

                try (ResultSet row = statement.executeQuery()) {
                    assertTrue(row.next(), "A felhasználó nem található: " + user.email());

                    String password = row.getString("PASSWORD");

                    assertEquals(user.name(), row.getString("NAME"));
                    assertEquals(user.email(), row.getString("EMAIL"));
                    assertEquals(user.phone(), row.getString("PHONE"));
                    assertEquals("USER", row.getString("ROLE"));
                    assertTrue(password.startsWith("$2"),
                            "A jelszónak BCrypt formában kell tárolódnia.");

                    System.out.println("""

                        Felhasználó ellenőrizve:
                          ID:         %d
                          Név:        %s
                          E-mail:     %s
                          Telefon:    %s
                          Szerepkör:  %s
                          Aktív:      %s
                          Jelszó:     BCrypt (%s...)
                        """.formatted(
                            row.getLong("ID"),
                            row.getString("NAME"),
                            row.getString("EMAIL"),
                            row.getString("PHONE"),
                            row.getString("ROLE"),
                            row.getBoolean("ACTIVE") ? "igen" : "nem",
                            password.substring(0, 7)));
                }
            }
        }

        System.out.println("==========================================");
        System.out.println("SIKERES ADATBÁZIS-ELLENŐRZÉS, felhasználók: " + users.size());
    }

    private void type(String fieldName, String text) {
        driver.findElement(By.name(fieldName)).sendKeys(text);
        lassitas();
    }

    private void lassitas() {
        if (TEST_DELAY <= 0) {
            return;
        }
        try {
            Thread.sleep(TEST_DELAY);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new RuntimeException("A teszt várakozása megszakadt!", e);
        }
    }
}