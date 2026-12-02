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
import org.openqa.selenium.support.ui.ExpectedConditions;
import org.openqa.selenium.support.ui.WebDriverWait;
import org.springframework.boot.SpringApplication;
import org.springframework.context.ConfigurableApplicationContext;

import java.time.Duration;
import java.util.List;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;

@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class LoginTestSeperateBrowser {

    private static final String BASE_URL = "http://localhost:8080/login";
    private static final String SUBMIT = "#loginForm button[type='submit']";

    /** Lassítás ms-ban. 0-ra állítva teljesen kikapcsol. */
    private static final int TEST_DELAY = 300;

    private ConfigurableApplicationContext app;
    private WebDriver driver;
    private WebDriverWait wait;

    // ---------- Életciklus ----------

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
        }
    }

    @BeforeEach
    void startBrowser() {
        driver = new ChromeDriver();
        wait = new WebDriverWait(driver, Duration.ofSeconds(10));
        driver.manage().window().maximize();
        lassitas();
    }

    @AfterEach
    void stopBrowser() {
        if (driver != null) {
            lassitas();
            driver.quit();
            driver = null;
        }
    }

    // ---------- Tesztek ----------

    @Test
    void hibasJelszoEsetenHibauzenet() {
        openLogin();
        type("email", "fjanos@kip.hu");
        type("password", "hibasjelszo");
        submit();

        WebElement error = wait.until(ExpectedConditions
                .visibilityOfElementLocated(By.cssSelector(".alert-danger")));
        lassitas();
        assertEquals("Hibás e-mail cím vagy jelszó!", error.getText());
    }

    /** Üres vagy hibás formátumú mezők: a böngésző nem engedi elküldeni. */
    @ParameterizedTest(name = "email=''{0}'', jelszo=''{1}'' -> ervenytelen mezo: {2}")
    @MethodSource("ervenytelenBemenetek")
    void ervenytelenBemenetetABongeszoElutasit(String email, String password, String mezo) {
        openLogin();
        type("email", email);
        type("password", password);
        submit();

        WebElement field = driver.findElement(By.id(mezo));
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
        openLogin();
        type("email", email);
        type("password", jelszo);
        submit();

        wait.until(ExpectedConditions.urlContains("/dashboard"));
        WebElement heading = wait.until(ExpectedConditions.visibilityOfElementLocated(
                By.xpath("//h2[contains(normalize-space(), 'Vezérlőpult')]")));
        lassitas();
        assertEquals("Vezérlőpult", heading.getText(),
                "Nem a megfelelő dashboard oldal töltődött be!");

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

    /**
     * Az első {@code darab} menüpont látszik, a többi nem.
     * USER: Időpontfoglalás | NURSE: +Ügyeleteim | DOCTOR: +Rendelési napjaim |
     * SENIOR: +Beosztások, Rendelők | DIRECTOR: +Adminisztráció
     */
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

    private void openLogin() {
        driver.get(BASE_URL);
        wait.until(ExpectedConditions.visibilityOfElementLocated(By.id("loginForm")));
        lassitas();
    }

    private void type(String id, String text) {
        driver.findElement(By.id(id)).sendKeys(text);
        lassitas();
    }

    private void submit() {
        driver.findElement(By.cssSelector(SUBMIT)).click();
        lassitas();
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