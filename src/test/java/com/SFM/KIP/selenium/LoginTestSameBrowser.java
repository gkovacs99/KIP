package com.SFM.KIP.selenium;

import com.SFM.KIP.KipApplication;
import org.junit.jupiter.api.*;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.openqa.selenium.By;
import org.openqa.selenium.JavascriptExecutor;
import org.openqa.selenium.WebDriver;
import org.openqa.selenium.WebElement;
import org.openqa.selenium.chrome.ChromeDriver;
import org.openqa.selenium.edge.EdgeDriver;
import org.openqa.selenium.edge.EdgeOptions;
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

    /** Lassítás ms-ban. 0-ra állítva teljesen kikapcsol. */
    private static final int TEST_DELAY = 300;

    // Dashboard kártyák címei (a dashboard.html sorrendjében)
    private static final String KOZELGO = "Közelgő időpontok";
    private static final String SAJAT_UGYELET = "Saját ügyeleteim";
    private static final String FUGGO_KERELEM = "Függőben lévő ügyeleti kérelmek";
    private static final String ORVOSOK_IDOPONTJAI = "Orvosok időpontjai";
    private static final String RENDELESI_NAPOK = "Saját rendelési napok";
    private static final String KIOSZTATLAN_SZOBAK = "Kiosztatlan szobák";
    private static final String OSSZES_ALKALMAZOTT = "Összes alkalmazott";

    private ConfigurableApplicationContext app;
    private WebDriver driver;
    private WebDriverWait wait;

    // ---------- Életciklus ----------

    @BeforeAll
    void startAppAndBrowser() {
        SpringApplication application = new SpringApplication(KipApplication.class);
        application.setAdditionalProfiles("dev");
        app = application.run("--server.port=8080");
        System.out.println("A KIP alkalmazás sikeresen elindult!");

        EdgeOptions options = new EdgeOptions();
        options.addArguments(
                "--disable-features=PasswordLeakDetection",
                "--disable-save-password-bubble");
        options.setExperimentalOption("prefs", Map.of(
                "credentials_enable_service", false,
                "profile.password_manager_enabled", false,
                "profile.password_manager_leak_detection", false));

        driver = new EdgeDriver(options);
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

    /** Belépés után: a menü és a dashboard kártyái pontosan az elvártak. */
    @ParameterizedTest(name = "{0}")
    @MethodSource("szerepkorok")
    void szerepkorJogosultsagok(String szerep, String email, String jelszo,
                                List<String> elvartMenu, List<String> elvartKartyak) {
        login(email, jelszo);
        assertDashboardLoaded(email);

        List<String> menu = visibleTexts("//nav//a");
        System.out.println(szerep + " menü: " + menu);
        assertEquals(elvartMenu, menu, szerep + " menüje eltér az elvárttól");

        List<String> kartyak = visibleTexts("//div[contains(@class,'card-body')]//h5");
        System.out.println(szerep + " kártyák: " + kartyak);
        assertEquals(elvartKartyak, kartyak, szerep + " dashboard kártyái eltérnek az elvárttól");
    }

    static Stream<Arguments> szerepkorok() {
        // A sec:authorize figyelembe veszi a szerepkör-hierarchiát,
        // ezért a magasabb szerepkörök az alacsonyabbak kártyáit és menüpontjait is látják.
        List<String> userMenu = List.of("KIP Rendszer", "Időpontok");
        List<String> staffMenu = List.of("KIP Rendszer", "Időpontok", "Ügyeletek");
        List<String> directorMenu = List.of(
                "KIP Admin", "Főoldal", "Időpontok", "Ügyeletek", "Adminisztráció");

        List<String> userCards = List.of(KOZELGO);
        List<String> nurseCards = List.of(KOZELGO, SAJAT_UGYELET, ORVOSOK_IDOPONTJAI);
        List<String> doctorCards = List.of(KOZELGO, SAJAT_UGYELET, ORVOSOK_IDOPONTJAI,
                RENDELESI_NAPOK);
        List<String> seniorCards = List.of(KOZELGO, SAJAT_UGYELET, FUGGO_KERELEM,
                ORVOSOK_IDOPONTJAI, RENDELESI_NAPOK, KIOSZTATLAN_SZOBAK);
        List<String> directorCards = List.of(KOZELGO, SAJAT_UGYELET, FUGGO_KERELEM,
                ORVOSOK_IDOPONTJAI, RENDELESI_NAPOK, KIOSZTATLAN_SZOBAK, OSSZES_ALKALMAZOTT);

        return Stream.of(
                Arguments.of("USER", "belek@kip.hu", "asd123", userMenu, userCards),
                Arguments.of("NURSE", "leva@kip.hu", "asd123", staffMenu, nurseCards),
                Arguments.of("DOCTOR", "dpeter@kip.hu", "asd123", staffMenu, doctorCards),
                Arguments.of("SENIOR", "fjanos@kip.hu", "asd123", staffMenu, seniorCards),
                Arguments.of("DIRECTOR", "admin@kip.hu", "admin123", directorMenu, directorCards)
        );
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

    /** A látható, nem üres elemek szövege dokumentumsorrendben. */
    private List<String> visibleTexts(String xpath) {
        List<String> texts = driver.findElements(By.xpath(xpath)).stream()
                .filter(WebElement::isDisplayed)
                .map(e -> e.getText().trim())
                .filter(t -> !t.isEmpty())
                .toList();
        lassitas();
        return texts;
    }
}