package com.SFM.KIP.selenium;

import com.SFM.KIP.KipApplication;
import org.junit.jupiter.api.*;
import org.openqa.selenium.By;
import org.openqa.selenium.JavascriptExecutor;
import org.openqa.selenium.TimeoutException;
import org.openqa.selenium.WebDriver;
import org.openqa.selenium.WebElement;
import org.openqa.selenium.edge.EdgeDriver;
import org.openqa.selenium.edge.EdgeOptions;
import org.openqa.selenium.support.ui.ExpectedConditions;
import org.openqa.selenium.support.ui.Select;
import org.openqa.selenium.support.ui.WebDriverWait;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.context.ConfigurableApplicationContext;

import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;

import static org.junit.jupiter.api.Assertions.*;

@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class UserTestSeperateBrowser {

    private static final String BASE_URL = "http://localhost:8080";

    private static final int TEST_DELAY = 800;

    private static final String USER_EMAIL = "belek@kip.hu";
    private static final String USER_PASSWORD = "asd123";
    private static final String SENIOR_EMAIL = "fjanos@kip.hu";
    private static final String SENIOR_PASSWORD = "asd123";
    private static final String DOCTOR_EMAIL = "dpeter@kip.hu";
    private static final String ADMIN_EMAIL = "admin@kip.hu";
    private static final String ADMIN_PASSWORD = "admin123";

    private static final String MANDATORY_FORM = "form[action='/duties/mandatory']";
    private static final String USERS_FORM_SUBMIT = "form[action='/admin/users'] button[type='submit']";

    private ConfigurableApplicationContext app;
    private WebDriver driver;
    private WebDriverWait wait;


    @BeforeAll
    void startApp() {
        app = new SpringApplicationBuilder(KipApplication.class)
                .profiles("dev")
                .web(WebApplicationType.SERVLET)
                .run("--server.port=8080");
    }

    @AfterAll
    void stopApp() {
        if (app != null) {
            app.close();
        }
    }

    @BeforeEach
    void startBrowserAndLogin() {
        EdgeOptions options = new EdgeOptions();
        options.addArguments(
                "--disable-features=PasswordLeakDetection",
                "--disable-save-password-bubble");
        options.setExperimentalOption("prefs", Map.of(
                "credentials_enable_service", false,
                "profile.password_manager_enabled", false,
                "profile.password_manager_leak_detection", false));

        driver = new EdgeDriver(options);
        wait = new WebDriverWait(driver, Duration.ofSeconds(15));
        driver.manage().window().maximize();

        loginAs(USER_EMAIL, USER_PASSWORD);
    }

    @AfterEach
    void stopBrowser() {
        if (driver != null) {
            driver.quit();
            driver = null;
        }
    }


    @Test
    void userBejelentkezes() {
        assertTrue(driver.getCurrentUrl().contains("/dashboard"),
                "A USER felhasználónak sikeresen be kell jelentkeznie.");
        assertTrue(driver.getPageSource().contains("Vezérlőpult"),
                "A vezérlőpultnak meg kell jelennie.");
    }

    @Test
    void idopontfoglalasiOldalMegjelenik() {
        openBooking();

        for (String id : List.of("departmentSelect", "doctorSelect", "slotSelect", "bookSubmitBtn")) {
            assertTrue(driver.findElement(By.id(id)).isDisplayed(), id + " nem látszik.");
        }
        assertTrue(driver.getPageSource().contains("Új időpont foglalása"));
    }

    @Test
    void orvosListaBetoltodik() {
        openBooking();
        selectFirstDepartment();

        Select doctors = new Select(driver.findElement(By.id("doctorSelect")));
        assertTrue(doctors.getOptions().size() > 1,
                "A kiválasztott részleghez orvosoknak kell tartozniuk.");
        assertTrue(driver.findElement(By.id("doctorSelect")).isEnabled(),
                "Az orvosválasztónak engedélyezettnek kell lennie.");
    }

    @Test
    void szabadIdopontokBetoltodnek() {
        openBooking();
        selectFirstDepartment();
        new Select(driver.findElement(By.id("doctorSelect"))).selectByIndex(1);
        lassitas();

        waitForSlots();

        assertTrue(new Select(driver.findElement(By.id("slotSelect"))).getOptions().size() > 1,
                "Az orvoshoz legalább egy szabad időpontnak kell tartoznia.");
        assertTrue(driver.findElement(By.id("slotSelect")).isEnabled(),
                "Az időpontválasztónak engedélyezettnek kell lennie.");
    }

    @Test
    void foglalasiOldalonMegjelenikAzIdopontokListaja() {
        driver.get(BASE_URL + "/my-appointments");
        wait.until(ExpectedConditions.visibilityOfElementLocated(By.tagName("table")));
        lassitas();

        assertTrue(driver.getPageSource().contains("Időpontok listája"),
                "Az időpontok táblázatának meg kell jelennie.");
    }


    @Test
    void userIdopontFoglalasEsLemondas() {
        openBooking();
        selectFirstDepartment();
        new Select(driver.findElement(By.id("doctorSelect"))).selectByIndex(1);
        lassitas();

        LocalDateTime selected = selectFirstSlot();
        submitBooking();

        // A frissen lefoglalt időpont megjelenik
        WebElement bookedRow = visible(appointmentRow(selected, "Lefoglalva"));

        // Lemondás
        WebElement cancel = bookedRow.findElement(By.cssSelector("form[action*='/cancel'] button"));
        ((JavascriptExecutor) driver).executeScript(
                "arguments[0].scrollIntoView({block:'center'});", cancel);
        lassitas();
        cancel.click();

        wait.until(ExpectedConditions.alertIsPresent());
        driver.switchTo().alert().accept();

        assertTrue(visible(By.cssSelector(".alert.alert-success")).getText()
                        .contains("Az időpont lemondása sikeres."),
                "A sikeres lemondás visszajelzésének meg kell jelennie.");
        assertTrue(visible(appointmentRow(selected, "Lemondva")).isDisplayed(),
                "A lemondott időpont státuszának Lemondva értékűnek kell lennie.");
        lassitas();
    }


    /** USER → ADMIN (rendelő) → SENIOR (kötelező ügyelet) → USER (foglalás). */
    @Test
    void userSikeresIdopontfoglalas() {
        logout();

        loginAs(ADMIN_EMAIL, ADMIN_PASSWORD);
        assignDoctorRoom();
        logout();

        loginAs(SENIOR_EMAIL, SENIOR_PASSWORD);
        String doctorId = createMandatoryDuty();
        logout();

        loginAs(USER_EMAIL, USER_PASSWORD);
        bookFirstSlot(doctorId);
    }

    /** Az admin a Belgyógyászat B-102 rendelőjéhez rendeli az orvost. */
    private void assignDoctorRoom() {
        driver.get(BASE_URL + "/admin/users");
        type(By.cssSelector("input[name='email']"), DOCTOR_EMAIL);
        click(By.cssSelector("form[action='/admin/users'] button[type='submit']"));

        click(By.xpath("//tr[td[normalize-space()='" + DOCTOR_EMAIL + "']]//a[contains(@href,'/edit')]"));

        new Select(visible(By.id("departmentId"))).selectByVisibleText("Belgyógyászat");
        wait.until(d -> d.findElements(By.cssSelector("#roomId option[data-department-id]")).stream()
                .anyMatch(o -> o.getText().trim().equals("B-102")));

        Select room = new Select(driver.findElement(By.id("roomId")));
        room.selectByVisibleText("B-102");
        assertEquals("B-102", room.getFirstSelectedOption().getText().trim(),
                "A B-102 rendelőt kell kiválasztani.");

        click(By.cssSelector(USERS_FORM_SUBMIT));
        wait.until(ExpectedConditions.urlContains("/admin/users"));

        assertFalse(visible(By.cssSelector(".alert.alert-success")).getText().isBlank(),
                "Az admin módosításáról visszajelzést kell kapni.");
    }

    private String createMandatoryDuty() {
        driver.get(BASE_URL + "/duties");
        visible(By.cssSelector(MANDATORY_FORM));

        Select doctor = new Select(visible(By.cssSelector(MANDATORY_FORM + " select[name='doctorId']")));
        assertTrue(doctor.getOptions().stream().anyMatch(o -> o.getText().trim().equals(DOCTOR_EMAIL)),
                "A kötelező ügyelet orvoslistájában szerepelnie kell a " + DOCTOR_EMAIL + " orvosnak.");
        doctor.selectByVisibleText(DOCTOR_EMAIL);

        String doctorId = doctor.getFirstSelectedOption().getAttribute("value");
        assertTrue(doctorId != null && !doctorId.isBlank());

        Select nurse = new Select(visible(By.cssSelector(MANDATORY_FORM + " select[name='nurseId']")));
        assertTrue(nurse.getOptions().size() > 1, "Legalább egy ápolónak szerepelnie kell a listában.");
        nurse.selectByIndex(1);
        lassitas();

        String date = LocalDate.now().plusDays(31).format(DateTimeFormatter.ISO_LOCAL_DATE);
        WebElement dateField = visible(By.cssSelector(MANDATORY_FORM + " input[name='date']"));
        ((JavascriptExecutor) driver).executeScript(
                "arguments[0].value = arguments[1];"
                        + "arguments[0].dispatchEvent(new Event('input', {bubbles:true}));"
                        + "arguments[0].dispatchEvent(new Event('change', {bubbles:true}));",
                dateField, date);
        assertEquals(date, dateField.getAttribute("value"), "A kötelező ügyelet dátuma nem megfelelő.");

        int hour = ThreadLocalRandom.current().nextInt(8, 16); // véletlen egyórás ügyelet
        type(By.cssSelector(MANDATORY_FORM + " input[name='startTime']"), String.format("%02d:00", hour));
        type(By.cssSelector(MANDATORY_FORM + " input[name='endTime']"), String.format("%02d:00", hour + 1));

        click(By.xpath("//form[@action='/duties/mandatory']"
                + "//button[contains(normalize-space(.),'Kötelező ügyelet létrehozása')]"));
        assertSuccess("A kötelező ügyeletet sikeresen létrehoztad.");

        return doctorId;
    }

    private void bookFirstSlot(String doctorId) {
        openBooking();
        selectDepartmentContainingDoctor(doctorId);

        new Select(driver.findElement(By.id("doctorSelect"))).selectByValue(doctorId);
        lassitas();

        LocalDateTime selected = selectFirstSlot();
        submitBooking();

        assertTrue(visible(appointmentRow(selected, "Lefoglalva")).isDisplayed(),
                "A lefoglalt időpontnak Lefoglalva státusszal kell megjelennie a táblázatban.");
        lassitas();
    }


    private void openBooking() {
        driver.get(BASE_URL + "/my-appointments");
        visible(By.id("departmentSelect"));
        lassitas();
    }

    private void selectFirstDepartment() {
        Select department = new Select(driver.findElement(By.id("departmentSelect")));
        Assumptions.assumeTrue(department.getOptions().size() > 1, "Nincs kiválasztható részleg.");

        department.selectByIndex(1);
        lassitas();
        wait.until(d -> d.findElements(By.cssSelector("#doctorSelect option")).size() > 1);
    }

    private void selectDepartmentContainingDoctor(String doctorId) {
        List<String> values = new Select(driver.findElement(By.id("departmentSelect"))).getOptions().stream()
                .map(o -> o.getAttribute("value"))
                .filter(v -> v != null && !v.isBlank())
                .toList();
        Assumptions.assumeTrue(!values.isEmpty(), "Nincs kiválasztható részleg.");

        for (String value : values) {
            new Select(driver.findElement(By.id("departmentSelect"))).selectByValue(value);
            try {
                wait.until(d -> !d.findElements(
                        By.cssSelector("#doctorSelect option[value='" + doctorId + "']")).isEmpty());
                return;
            } catch (TimeoutException ignored) {
                // Ez a részleg nem tartalmazza a keresett orvost.
            }
        }
        Assumptions.abort("A SENIOR által kiválasztott orvos nem található a USER részleglistájában.");
    }


    private void waitForSlots() {
        wait.until(d -> {
            WebElement slot = d.findElement(By.id("slotSelect"));
            return slot.isEnabled() && new Select(slot).getOptions().size() > 1;
        });
    }


    private LocalDateTime selectFirstSlot() {
        waitForSlots();

        WebElement slotElement = driver.findElement(By.id("slotSelect"));
        ((JavascriptExecutor) driver).executeScript(
                "arguments[0].scrollIntoView({block:'center'});", slotElement);
        lassitas();

        Select slots = new Select(slotElement);
        String value = slots.getOptions().stream()
                .map(o -> o.getAttribute("value"))
                .filter(v -> v != null && !v.isBlank())
                .findFirst()
                .orElseThrow(() -> new AssertionError("Nem található elérhető időpont."));

        slots.selectByValue(value);
        lassitas();
        assertEquals(value, slots.getFirstSelectedOption().getAttribute("value"),
                "Nem sikerült kiválasztani az időpontot.");

        return LocalDateTime.parse(value);
    }


    private void submitBooking() {
        WebElement submit = wait.until(ExpectedConditions.elementToBeClickable(By.id("bookSubmitBtn")));
        assertTrue(submit.isEnabled(),
                "Az időpont kiválasztása után a foglalás gombnak engedélyezettnek kell lennie.");
        submit.click();

        wait.until(ExpectedConditions.urlContains("/my-appointments"));
        assertTrue(visible(By.cssSelector(".alert.alert-success")).getText()
                        .contains("Sikeresen lefoglalta az időpontot."),
                "A sikeres foglalás visszajelzésének meg kell jelennie.");
    }


    private By appointmentRow(LocalDateTime time, String status) {
        String date = time.format(DateTimeFormatter.ofPattern("yyyy.MM.dd."));
        String hhmm = time.format(DateTimeFormatter.ofPattern("HH:mm"));
        return By.xpath("//table//tr[.//td[contains(normalize-space(.),'" + date + "')]"
                + " and .//td[contains(normalize-space(.),'" + hhmm + "')]"
                + " and .//td[contains(normalize-space(.),'" + status + "')]]");
    }



    private void loginAs(String email, String password) {
        driver.get(BASE_URL + "/login");
        type(By.id("email"), email);
        type(By.id("password"), password);
        driver.findElement(By.cssSelector("#loginForm button[type='submit']")).click();
        wait.until(ExpectedConditions.urlContains("/dashboard"));
        lassitas();
    }

    private void logout() {
        click(By.cssSelector("form[action='/logout'] button"));
        wait.until(ExpectedConditions.urlContains("/login"));
        lassitas();
    }

    private WebElement visible(By locator) {
        return wait.until(ExpectedConditions.visibilityOfElementLocated(locator));
    }

    private void type(By locator, String text) {
        WebElement field = visible(locator);
        field.clear();
        field.sendKeys(text);
        lassitas();
    }


    private void click(By locator) {
        WebElement element = visible(locator);
        ((JavascriptExecutor) driver).executeScript(
                "arguments[0].scrollIntoView({behavior:'instant', block:'center'});", element);
        lassitas();
        wait.until(ExpectedConditions.elementToBeClickable(locator)).click();
        lassitas();
    }

    private void assertSuccess(String expected) {
        WebElement message = visible(By.cssSelector(".alert-success"));
        assertTrue(message.getText().contains(expected),
                "A sikeres visszajelzés szövege nem megfelelő. Kapott szöveg: " + message.getText());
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
        }
    }
}