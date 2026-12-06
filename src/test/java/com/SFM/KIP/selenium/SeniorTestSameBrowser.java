package com.SFM.KIP.selenium;

import com.SFM.KIP.KipApplication;
import org.junit.jupiter.api.*;
import org.openqa.selenium.Alert;
import org.openqa.selenium.By;
import org.openqa.selenium.JavascriptExecutor;
import org.openqa.selenium.TimeoutException;
import org.openqa.selenium.WebDriver;
import org.openqa.selenium.WebElement;
import org.openqa.selenium.chrome.ChromeDriver;
import org.openqa.selenium.support.ui.ExpectedConditions;
import org.openqa.selenium.support.ui.Select;
import org.openqa.selenium.support.ui.WebDriverWait;
import org.springframework.boot.SpringApplication;
import org.springframework.context.ConfigurableApplicationContext;

import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

@TestInstance(TestInstance.Lifecycle.PER_CLASS)
public class SeniorTestSameBrowser {

    private static final String BASE_URL = "http://localhost:8080";
    private static final String EMAIL = "fjanos@kip.hu";
    private static final String PASSWORD = "asd123";
    private static final String DOCTOR_EMAIL = "dpeter@kip.hu";

    /** Lassítás ms-ban. 0-ra állítva teljesen kikapcsol. */
    private static final int TEST_DELAY = 1500;

    private static final String DUTY_FORM = "form[action='/duties']";
    private static final String MANDATORY_FORM = "form[action='/duties/mandatory']";

    private ConfigurableApplicationContext app;
    private WebDriver driver;
    private WebDriverWait wait;
    private int counter;

    /** Egy teszt által létrehozott saját ügyeleti kérelem azonosító adatai. */
    private record Duty(LocalDate date, String start, String end) { }

    // ---------- Életciklus ----------

    @BeforeAll
    void startAppAndBrowser() {
        app = new SpringApplication(KipApplication.class)
                .run("--spring.profiles.active=dev", "--server.port=8080");

        driver = new ChromeDriver();
        wait = new WebDriverWait(driver, Duration.ofSeconds(15));
        driver.manage().window().maximize();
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

    /** Minden teszt előtt tiszta böngészőállapot, belépés SENIOR-ként. */
    @BeforeEach
    void loginAsSenior() {
        driver.get(BASE_URL + "/login");
        driver.manage().deleteAllCookies();
        ((JavascriptExecutor) driver).executeScript(
                "window.localStorage.clear(); window.sessionStorage.clear();");
        driver.get(BASE_URL + "/login");

        type(By.name("email"), EMAIL);
        type(By.name("password"), PASSWORD);
        click(By.cssSelector("button[type='submit']"));

        wait.until(ExpectedConditions.urlContains("/dashboard"));
        lassitas();
    }

    // ---------- Tesztek ----------

    @Test
    void dashboardMegjelenikAKartyakkal() {
        assertTrue(driver.getCurrentUrl().contains("/dashboard"));

        for (String card : List.of("Közelgő időpontok", "Saját ügyeleteim",
                "Függőben lévő ügyeleti kérelmek", "Kiosztatlan szobák",
                "Orvosok időpontjai", "Saját rendelési napok")) {
            WebElement title = wait.until(ExpectedConditions.visibilityOfElementLocated(
                    By.xpath("//h5[contains(normalize-space(.),'" + card + "')]")));
            assertTrue(title.isDisplayed(), "A(z) '" + card + "' kártyának látszania kell.");
        }
    }

    @Test
    void menuLinkekEsAdminRejtve() {
        for (String path : List.of("/my-appointments", "/duties")) {
            WebElement link = wait.until(ExpectedConditions.visibilityOfElementLocated(
                    By.xpath("//a[contains(@href,'" + path + "')]")));
            assertTrue(link.isDisplayed());
        }

        assertTrue(driver.findElements(By.xpath("//a[contains(@href,'/admin')]")).isEmpty(),
                "A SENIOR felhasználó számára nem jelenhet meg az admin menü.");
    }

    @Test
    void ugyeletekOldalMegnyilik() {
        openDuties();

        assertTrue(driver.getCurrentUrl().contains("/duties"));
        assertTrue(wait.until(ExpectedConditions.visibilityOfElementLocated(
                By.xpath("//*[self::h1 or self::h2 or self::h3]"
                        + "[contains(normalize-space(.),'Ügyeletek kezelése')]"))).isDisplayed());
    }

    @Test
    void ujUgyeletiKerelemElkuldese() {
        Duty duty = createOwnDuty();

        WebElement row = wait.until(ExpectedConditions.visibilityOfElementLocated(ownDutyRow(duty)));
        assertTrue(row.getText().contains("Jóváhagyásra vár"),
                "Az új kérelem státuszának jóváhagyásra várónak kell lennie. Sor: " + row.getText());
    }

    /**
     * Az elvárt működés: a SENIOR törölheti a saját, függőben lévő kérelmét.
     * Amíg az alkalmazás nem engedi (a DutyController most csak a DOCTOR-nak),
     * ez a teszt bukik; az app ehhez igazítandó.
     */
    @Test
    void seniorSajatKerelmetTorol() {
        Duty duty = createOwnDuty();
        By row = ownDutyRow(duty);

        WebElement created = wait.until(ExpectedConditions.visibilityOfElementLocated(row));
        assertTrue(created.getText().contains("Jóváhagyásra vár"),
                "A törlés előtt a kérelemnek függőben lévő állapotban kell lennie. Sor: " + created.getText());

        By delete = By.xpath(rowXpath(duty) + "//form[contains(@action,'/delete')]//button");
        assertFalse(driver.findElements(delete).isEmpty(),
                "A saját, függőben lévő kérelem mellett meg kell jelennie a törlés gombnak.");

        click(delete);
        acceptConfirmIfPresent();

        assertSuccess("Az ügyeleti kérelmet sikeresen törölted.");
        assertTrue(driver.findElements(row).isEmpty(),
                "A törölt kérelemnek el kell tűnnie a saját ügyeletek közül.");
    }

    @Test
    void kotelezoUgyeletLetrehozasa() {
        openDuties();

        Select doctor = new Select(wait.until(ExpectedConditions.visibilityOfElementLocated(
                By.cssSelector(MANDATORY_FORM + " select[name='doctorId']"))));
        assertTrue(doctor.getOptions().stream().anyMatch(o -> o.getText().trim().equals(DOCTOR_EMAIL)),
                "A " + DOCTOR_EMAIL + " orvosnak szerepelnie kell a listában.");
        doctor.selectByVisibleText(DOCTOR_EMAIL);

        selectFirstOption(MANDATORY_FORM + " select[name='nurseId']", "ápolónak");
        fillDutyForm(MANDATORY_FORM, LocalDate.now().plusDays(31), "11:00", "12:00");
        click(By.xpath("//form[@action='/duties/mandatory']"
                + "//button[contains(normalize-space(.),'Kötelező ügyelet létrehozása')]"));

        // A kiválasztott orvos lesz az employee, ezért nem jelenik meg a SENIOR saját ügyeletei között.
        assertSuccess("A kötelező ügyeletet sikeresen létrehoztad.");
    }

    @Test
    void sikeresKijelentkezes() {
        click(By.cssSelector("form[action='/logout'] button"));

        wait.until(ExpectedConditions.urlContains("/login"));
        assertTrue(driver.getCurrentUrl().contains("/login"),
                "Kijelentkezés után a bejelentkezési oldalnak kell megjelennie.");
    }

    // ---------- Segédmetódusok ----------

    /**
     * Egyedi dátummal és idővel elküld egy saját kérelmet, így a korábbi futások
     * rekordjai nem keverednek az aktuális teszt rekordjával.
     */
    private Duty createOwnDuty() {
        long unique = System.currentTimeMillis() + counter++;
        LocalDate date = LocalDate.now().plusDays(30 + (unique % 365));
        LocalTime startTime = LocalTime.MIDNIGHT.plusMinutes(((unique / 1000) % 92) * 15L);
        DateTimeFormatter hhmm = DateTimeFormatter.ofPattern("HH:mm");
        Duty duty = new Duty(date, startTime.format(hhmm), startTime.plusHours(1).format(hhmm));
        System.out.println("Teszt ügyelet: " + duty);

        openDuties();
        fillDutyForm(DUTY_FORM, duty.date(), duty.start(), duty.end());
        selectFirstOption(DUTY_FORM + " select[name='nurseId']", "ápolónak");
        click(By.xpath("//form[@action='/duties']"
                + "//button[contains(normalize-space(.),'Kérelem elküldése')]"));

        assertSuccess("Az ügyeleti kérelmet sikeresen elküldted.");
        return duty;
    }

    private void openDuties() {
        driver.get(BASE_URL + "/duties");
        wait.until(ExpectedConditions.visibilityOfElementLocated(By.cssSelector(DUTY_FORM)));
        lassitas();
    }

    private void type(By locator, String text) {
        WebElement field = wait.until(ExpectedConditions.visibilityOfElementLocated(locator));
        field.clear();
        field.sendKeys(text);
    }

    /** Görgetés az elemhez, majd kattintás. */
    private void click(By locator) {
        WebElement element = wait.until(ExpectedConditions.visibilityOfElementLocated(locator));
        ((JavascriptExecutor) driver).executeScript(
                "arguments[0].scrollIntoView({behavior: 'instant', block: 'center'});", element);
        lassitas();
        wait.until(ExpectedConditions.elementToBeClickable(locator)).click();
    }

    /** Dátum, kezdő és záró idő kitöltése az adott űrlapban (a form CSS selectorával). */
    private void fillDutyForm(String form, LocalDate date, String start, String end) {
        WebElement dateField = wait.until(ExpectedConditions.visibilityOfElementLocated(
                By.cssSelector(form + " input[name='date']")));
        String value = date.format(DateTimeFormatter.ISO_LOCAL_DATE);
        ((JavascriptExecutor) driver).executeScript(
                "arguments[0].value = arguments[1];"
                        + "arguments[0].dispatchEvent(new Event('input', { bubbles: true }));"
                        + "arguments[0].dispatchEvent(new Event('change', { bubbles: true }));",
                dateField, value);
        assertEquals(value, dateField.getAttribute("value"), "A dátummező értéke nem megfelelő!");

        for (String[] time : new String[][]{{"startTime", start}, {"endTime", end}}) {
            By field = By.cssSelector(form + " input[name='" + time[0] + "']");
            type(field, time[1]);
            assertEquals(time[1], driver.findElement(field).getAttribute("value"),
                    "Az időmező értéke nem megfelelő!");
        }
    }

    private void selectFirstOption(String css, String what) {
        Select select = new Select(wait.until(ExpectedConditions
                .visibilityOfElementLocated(By.cssSelector(css))));
        assertTrue(select.getOptions().size() > 1,
                "Legalább egy " + what + " szerepelnie kell a listában.");
        select.selectByIndex(1);
        lassitas();
    }

    private void assertSuccess(String expected) {
        WebElement message = wait.until(ExpectedConditions
                .visibilityOfElementLocated(By.cssSelector(".alert-success")));
        assertTrue(message.getText().contains(expected),
                "A sikeres visszajelzés szövege nem megfelelő. Kapott szöveg: " + message.getText());
        lassitas();
    }

    private void acceptConfirmIfPresent() {
        try {
            Alert alert = new WebDriverWait(driver, Duration.ofSeconds(3))
                    .until(ExpectedConditions.alertIsPresent());
            alert.accept();
        } catch (TimeoutException ignored) {
            // Nem jelent meg megerősítő ablak.
        }
    }

    /** A "Saját ügyeleteim" kártya sora dátum, kezdő és záró idő alapján (a teljes sor szövegében keres). */
    private static String rowXpath(Duty duty) {
        String formattedDate = duty.date().format(DateTimeFormatter.ofPattern("yyyy.MM.dd."));
        return "//div[contains(@class,'card')][.//h5[contains(.,'Saját ügyeleteim')]]//tbody/tr["
                + "contains(normalize-space(.),'" + formattedDate + "')"
                + " and contains(normalize-space(.),'" + duty.start() + "')"
                + " and contains(normalize-space(.),'" + duty.end() + "')]";
    }

    private static By ownDutyRow(Duty duty) {
        return By.xpath(rowXpath(duty));
    }

    private void lassitas() {
        if (TEST_DELAY <= 0) {
            return;
        }
        try {
            Thread.sleep(TEST_DELAY);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}