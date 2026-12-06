package com.SFM.KIP.selenium;

import com.SFM.KIP.KipApplication;
import org.junit.jupiter.api.*;
import org.openqa.selenium.By;
import org.openqa.selenium.JavascriptExecutor;
import org.openqa.selenium.WebDriver;
import org.openqa.selenium.WebElement;
import org.openqa.selenium.chrome.ChromeDriver;
import org.openqa.selenium.edge.EdgeDriver;
import org.openqa.selenium.support.ui.ExpectedConditions;
import org.openqa.selenium.support.ui.WebDriverWait;
import org.springframework.boot.SpringApplication;
import org.springframework.context.ConfigurableApplicationContext;

import java.time.Duration;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

@TestInstance(TestInstance.Lifecycle.PER_CLASS)

class RegTestSeperateBrowser {

    private static final String REGISTER_URL = "http://localhost:8080/register";
    private static final String VALID_PASSWORD = "TesztJelszo123!";

    private static final int TEST_DELAY = 300;

    private ConfigurableApplicationContext app;
    private WebDriver driver;
    private WebDriverWait wait;

    @BeforeAll
    void startApp() {
        SpringApplication application = new SpringApplication(KipApplication.class);
        application.setAdditionalProfiles("dev");
        app = application.run("--server.port=8080");
        System.out.println("A KIP alkalmazás sikeresen elindult!");
    }

    @AfterAll
    void stopApp() {
        if (app != null) {
            app.close();
            System.out.println("A KIP alkalmazás sikeresen leállt!");
        }
    }

    @BeforeEach
    void startBrowser() {
        driver = new EdgeDriver();
        wait = new WebDriverWait(driver, Duration.ofSeconds(10));
        driver.manage().window().maximize();
        lassitas();
        openRegisterPage();
    }

    @AfterEach
    void stopBrowser() {
        if (driver != null) {
            lassitas();
            driver.quit();
            driver = null;
        }
    }

    @Test
    void sikeresRegisztracio() {
        register("Selenium Teszt", uniqueEmail(), uniquePhone(), VALID_PASSWORD, VALID_PASSWORD);

        wait.until(ExpectedConditions.urlContains("/login"));
        lassitas();
    }

    @Test
    void rovidJelszoEsetenHiba() {
        register("Selenium Teszt", uniqueEmail(), uniquePhone(), "Rovid123!", "Rovid123!");

        assertEquals("A jelszó legalább 12 karakter legyen",
                errorText("#password ~ .text-danger"));
    }

    @Test
    void hibasEmailEsetenHiba() {
        register("Selenium Teszt", "hibas-email", uniquePhone(), VALID_PASSWORD, VALID_PASSWORD);

        WebElement email = driver.findElement(By.id("email"));
        assertEquals("email", email.getAttribute("type"),
                "Az e-mail mezőnek email típusúnak kell lennie.");

        assertFalse(isValid(email), "A hibás e-mail címet el kellene utasítania a böngészőnek");
        String message = validationMessage(email);
        assertFalse(message.isBlank(), "Nincs böngészővalidációs hibaüzenet");
        System.out.println("E-mail böngészővalidációs üzenete: " + message);
        lassitas();
    }

    @Test
    void elteroJelszavakEsetenNemSzabadRegisztralni() {
        register("Selenium Teszt", uniqueEmail(), uniquePhone(), VALID_PASSWORD, "MasikJelszo123!");

        wait.until(ExpectedConditions.or(
                ExpectedConditions.visibilityOfElementLocated(By.cssSelector("#confirmPassword ~ .text-danger")),
                ExpectedConditions.urlContains("/login")));
        lassitas();

        assertFalse(driver.getCurrentUrl().contains("/login"),
                "HIBA: A rendszer eltérő jelszavakkal is engedélyezte a regisztrációt!");
    }

    @Test
    void marRegisztraltEmailEsetenHiba() {
        String email = uniqueEmail();

        register("Selenium Teszt", email, uniquePhone(), VALID_PASSWORD, VALID_PASSWORD);
        wait.until(ExpectedConditions.urlContains("/login"));

        openRegisterPage();
        register("Második Selenium Teszt", email, uniquePhone(), VALID_PASSWORD, VALID_PASSWORD);

        assertEquals("A megadott e-mail cím már regisztrálva van.",
                errorText("#email ~ .text-danger"));
    }

    private void openRegisterPage() {
        driver.get(REGISTER_URL);
        wait.until(ExpectedConditions.visibilityOfElementLocated(By.id("name")));
        lassitas();
    }

    private void register(String name, String email, String phone, String password, String confirm) {
        type("name", name);
        type("email", email);
        type("phone", phone);
        type("password", password);
        type("confirmPassword", confirm);
        driver.findElement(By.cssSelector("form button[type='submit']")).click();
        lassitas();
    }

    private void type(String id, String text) {
        driver.findElement(By.id(id)).sendKeys(text);
        lassitas();
    }

    private String errorText(String css) {
        WebElement error = wait.until(
                ExpectedConditions.visibilityOfElementLocated(By.cssSelector(css)));
        lassitas();
        return error.getText();
    }

    private boolean isValid(WebElement field) {
        return (Boolean) ((JavascriptExecutor) driver)
                .executeScript("return arguments[0].checkValidity();", field);
    }

    private String validationMessage(WebElement field) {
        return (String) ((JavascriptExecutor) driver)
                .executeScript("return arguments[0].validationMessage;", field);
    }

    private static String uniqueEmail() {
        return "selenium_" + UUID.randomUUID() + "@gmail.com";
    }

    private static String uniquePhone() {
        return "+3630" + (1_000_000 + (int) (Math.random() * 9_000_000));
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