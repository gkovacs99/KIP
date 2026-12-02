package com.SFM.KIP;

import org.junit.jupiter.api.*;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.openqa.selenium.By;
import org.openqa.selenium.JavascriptExecutor;
import org.openqa.selenium.WebDriver;
import org.openqa.selenium.WebElement;
import org.openqa.selenium.chrome.ChromeDriver;
import org.openqa.selenium.chrome.ChromeOptions;
import org.openqa.selenium.support.ui.ExpectedConditions;
import org.openqa.selenium.support.ui.WebDriverWait;
import org.springframework.boot.SpringApplication;
import org.springframework.context.ConfigurableApplicationContext;

import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;

@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class LoginTestSameBrowser {

    private static final String BASE_URL = "http://localhost:8080/login";
    private static final String SUBMIT = "#loginForm button[type='submit']";

    private static final int TEST_DELAY = 300;

    private ConfigurableApplicationContext app;
    private WebDriver driver;
    private WebDriverWait wait;

    // ---------- Életciklus ----------

    @BeforeAll
    void startAppAndBrowser() {
        // 1. Spring Boot alkalmazás indítása
        SpringApplication application = new SpringApplication(KipApplication.class);
        application.setAdditionalProfiles("dev");
        app = application.run("--server.port=8080");
        System.out.println("A KIP alkalmazás sikeresen elindult!");

        // 2. Böngésző indítása
        ChromeOptions options = new ChromeOptions();
        options.addArguments(
                "--disable-features=PasswordLeakDetection",
                "--disable-save-password-bubble");
        options.setExperimentalOption("prefs", Map.of(
                "credentials_enable_service", false,
                "profile.password_manager_enabled", false,
                "profile.password_manager_leak_detection", false));

        driver = new ChromeDriver(options);
        wait = new WebDriverWait(driver, Duration.ofSeconds(10));
        driver.manage().window().maximize();
        lassitas();
    }

    @AfterAll
    void stopBrowserAndApp() {
        try {
            if (driver != null) {
                lassitas();
                driver.quit();
            }
        } finally {
            // Az app leállítása akkor is megtörténik, ha a böngésző bezárása hibázik
            if (app != null) {
                app.close();
            }
        }
    }

    /** Minden teszt előtt tiszta böngészőállapot és üres login oldal. */
    @BeforeEach
    void resetBrowser() {
        driver.get(BASE_URL);
        driver.manage().deleteAllCookies();
        ((JavascriptExecutor) driver).executeScript(
                "window.localStorage.clear(); window.sessionStorage.clear();");
        driver.get(BASE_URL);
        wait.until(ExpectedConditions.visibilityOfElementLocated(By.id("loginForm")));
        lassitas();
    }

    // ---------- Tesztek ----------

    @Test
    void hibasJelszoEsetenHibauzenet() {
        login("fjanos@kip.hu", "hibasjelszo");

        WebElement error = wait.until(ExpectedConditions
                .visibilityOfElementLocated(By.cssSelector(".alert-danger")));
        lassitas();
        assertEquals("Hibás e-mail cím vagy jelszó!", error.getText());
    }

    /** Üres vagy hibás formátumú mezők: a böngésző nem engedi elküldeni. */
    @ParameterizedTest(name = "email=''{0}'', jelszo=''{1}'' -> ervenytelen mezo: {2}")
    @MethodSource("ervenytelenBemenetek")
    void ervenytelenBemenetetABongeszoElutasit(String email, String password, String mezo) {
        login(email, password);

        WebElement field = driver.findElement(By.id(mezo));
        assertNotNull(field.getAttribute("required"),
                mezo + " mezőnek kötelezőnek kell lennie!");
        assertFalse(isValid(field), mezo + " mezőt el kellene utasítania a böngészőnek");

        String message = validationMessage(field);
        assertFalse(message.isBlank(), mezo + " mezőhöz nem tartozik validációs üzenet");
        System.out.println(mezo + " böngészővalidációs üzenete: " + message);
        lassitas();
    }

    static Stream<Arguments> ervenytelenBemenetek() {
        return Stream.of(
                Arguments.of("", "", "email"),
                Arguments.of("", "asd123", "email"),
                Arguments.of("fjanos@kip.hu", "", "password"),
                Arguments.of("hibas-email", "asd123", "email")
        );
    }

    /** Minden szerepkör: belépés + menüpontok ellenőrzése. */
    @ParameterizedTest(name = "{0}")
    @MethodSource("szerepkorok")
    void szerepkorJogosultsagok(String szerep, String email, String jelszo,
                                List<String> lathato, List<String> nemLathato) {
        login(email, jelszo);
        assertDashboardLoaded(email);

        lathato.forEach(m ->
                assertTrue(isMenuVisible(m), "'" + m + "' látszódjon (" + szerep + ")"));
        nemLathato.forEach(m ->
                assertFalse(isMenuVisible(m), "'" + m + "' ne látszódjon (" + szerep + ")"));
    }

    static Stream<Arguments> szerepkorok() {
        List<String> osszes = List.of("Időpontfoglalás", "Ügyeleteim", "Rendelési napjaim",
                "Beosztások", "Rendelők", "Adminisztráció");

        return Stream.of(
                szerep("USER", "belek@kip.hu", "asd123", osszes, 1),
                szerep("NURSE", "leva@kip.hu", "asd123", osszes, 2),
                szerep("DOCTOR", "dpeter@kip.hu", "asd123", osszes, 3),
                szerep("SENIOR", "fjanos@kip.hu", "asd123", osszes, 5),
                szerep("DIRECTOR", "admin@kip.hu", "admin123", osszes, 6)
        );
    }

    /** Az első {@code darab} menüpont látszik, a többi nem. */
    private static Arguments szerep(String nev, String email, String jelszo,
                                    List<String> osszes, int darab) {
        return Arguments.of(nev, email, jelszo,
                osszes.subList(0, darab), osszes.subList(darab, osszes.size()));
    }

    // ---------- Segédmetódusok ----------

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

    private void type(String id, String text) {
        driver.findElement(By.id(id)).sendKeys(text);
        lassitas();
    }

    /** Kitölti és elküldi a login űrlapot. */
    private void login(String email, String password) {
        type("email", email);
        type("password", password);
        driver.findElement(By.cssSelector(SUBMIT)).click();
        lassitas();
    }

    /** Sikeres belépés ellenőrzése; hiba esetén a login oldal üzenetével bukik. */
    private void assertDashboardLoaded(String email) {
        wait.until(ExpectedConditions.or(
                ExpectedConditions.urlContains("/dashboard"),
                ExpectedConditions.visibilityOfElementLocated(By.cssSelector(".alert-danger"))));

        if (!driver.getCurrentUrl().contains("/dashboard")) {
            List<WebElement> errors = driver.findElements(By.cssSelector(".alert-danger"));
            String hiba = errors.isEmpty() ? "nem jelent meg hibaüzenet" : errors.get(0).getText();
            fail("Sikertelen bejelentkezés: " + email + ". Hibaüzenet: " + hiba
                    + ". URL: " + driver.getCurrentUrl());
        }

        WebElement heading = wait.until(ExpectedConditions.visibilityOfElementLocated(
                By.xpath("//h2[contains(normalize-space(), 'Vezérlőpult')]")));
        lassitas();
        assertEquals("Vezérlőpult", heading.getText(),
                "Nem a megfelelő dashboard oldal töltődött be!");
    }

    private boolean isValid(WebElement field) {
        return (Boolean) ((JavascriptExecutor) driver)
                .executeScript("return arguments[0].checkValidity();", field);
    }

    private String validationMessage(WebElement field) {
        return (String) ((JavascriptExecutor) driver)
                .executeScript("return arguments[0].validationMessage;", field);
    }

    private boolean isMenuVisible(String text) {
        boolean visible = driver
                .findElements(By.xpath("//nav//a[normalize-space()='" + text + "']"))
                .stream().anyMatch(WebElement::isDisplayed);
        lassitas();
        return visible;
    }
}