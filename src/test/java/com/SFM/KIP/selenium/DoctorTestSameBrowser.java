package com.SFM.KIP.selenium;

import com.SFM.KIP.KipApplication;
import org.junit.jupiter.api.*;
import org.openqa.selenium.By;
import org.openqa.selenium.JavascriptExecutor;
import org.openqa.selenium.WebDriver;
import org.openqa.selenium.WebElement;
import org.openqa.selenium.chrome.ChromeDriver;
import org.openqa.selenium.chrome.ChromeOptions;
import org.openqa.selenium.support.ui.ExpectedConditions;
import org.openqa.selenium.support.ui.Select;
import org.openqa.selenium.support.ui.WebDriverWait;
import org.springframework.boot.SpringApplication;
import org.springframework.context.ConfigurableApplicationContext;

import java.time.Duration;
import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

@TestInstance(TestInstance.Lifecycle.PER_CLASS)
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
public class DoctorTestSameBrowser {

    private static final String BASE_URL = "http://localhost:8080";
    private static final String DOCTOR_EMAIL = "dpeter@kip.hu";
    private static final String DOCTOR_PASSWORD = "asd123";

    /** Lassítás ms-ban. 0-ra állítva teljesen kikapcsol. */
    private static final int TEST_DELAY = 800;

    private static final By DUTY_FORM = By.cssSelector("form[action='/duties']");
    private static final By SUBMIT_REQUEST =
            By.xpath("//button[contains(normalize-space(.),'Kérelem elküldése')]");
    private static final By DELETE_BUTTON = By.xpath(
            "//form[contains(@action,'/duties/') and contains(@action,'/delete')]"
                    + "//button[contains(normalize-space(.),'Törlés')]");

    private ConfigurableApplicationContext app;
    private WebDriver driver;
    private WebDriverWait wait;

    // ---------- Életciklus ----------

    @BeforeAll
    void startAppAndBrowser() {
        app = new SpringApplication(KipApplication.class)
                .run("--spring.profiles.active=dev", "--server.port=8080");

        ChromeOptions options = new ChromeOptions();
        options.addArguments("--start-maximized");
        driver = new ChromeDriver(options);
        wait = new WebDriverWait(driver, Duration.ofSeconds(10));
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

    /** Minden teszt előtt tiszta böngészőállapot, belépés orvosként. */
    @BeforeEach
    void loginAsDoctor() {
        driver.get(BASE_URL + "/login");
        driver.manage().deleteAllCookies();
        ((JavascriptExecutor) driver).executeScript(
                "window.localStorage.clear(); window.sessionStorage.clear();");
        driver.get(BASE_URL + "/login");

        WebElement email = wait.until(ExpectedConditions
                .visibilityOfElementLocated(By.cssSelector("input[type='email']")));
        email.sendKeys(DOCTOR_EMAIL);
        driver.findElement(By.cssSelector("input[type='password']")).sendKeys(DOCTOR_PASSWORD);
        driver.findElement(By.cssSelector("button[type='submit']")).click();

        wait.until(ExpectedConditions.not(ExpectedConditions.urlContains("/login")));
        lassitas();
    }

    // ---------- Ügyeletkezelő oldal ----------

    @Test
    @Order(1)
    void orvosMegnyitjaAzUgyeletKezeloOldalt() {
        openDuties();

        assertTrue(driver.getCurrentUrl().contains("/duties"),
                "Az orvosnak az ügyeletkezelő oldalon kell lennie.");
        assertTrue(isPresent(textContains("Ügyeletek kezelése")));
        assertTrue(isPresent(textContains("Saját ügyeleteim")),
                "A saját ügyeletek szekciónak láthatónak kell lennie.");
    }

    @Test
    @Order(2)
    void orvosLatjaAzUgyeletiKerelemUrlapjat() {
        openDuties();

        assertEquals("date", driver.findElement(By.name("date")).getAttribute("type"));
        assertEquals("time", driver.findElement(By.name("startTime")).getAttribute("type"));
        assertEquals("time", driver.findElement(By.name("endTime")).getAttribute("type"));

        for (String name : List.of("date", "startTime", "endTime", "nurseId")) {
            WebElement field = driver.findElement(By.name(name));
            assertTrue(field.isDisplayed() && field.isEnabled(), name + " mezőnek elérhetőnek kell lennie.");
        }

        WebElement submit = driver.findElement(SUBMIT_REQUEST);
        assertTrue(submit.isDisplayed() && submit.isEnabled());

        assertTrue(new Select(driver.findElement(By.name("nurseId"))).getOptions().size() > 1,
                "Legalább egy ápolónak szerepelnie kell a választóban.");
    }

    @Test
    @Order(3)
    void orvosOnkentesUgyeletiKerelemLetrehozasaEsTorlese() {
        openDuties();

        String date = LocalDate.now().plusDays(30).toString(); // yyyy-MM-dd
        ((JavascriptExecutor) driver).executeScript(
                "arguments[0].value = arguments[1];"
                        + "arguments[0].dispatchEvent(new Event('input',{bubbles:true}));"
                        + "arguments[0].dispatchEvent(new Event('change',{bubbles:true}));",
                driver.findElement(By.name("date")), date);

        driver.findElement(By.name("startTime")).sendKeys("08:00");
        driver.findElement(By.name("endTime")).sendKeys("16:00");
        new Select(driver.findElement(By.name("nurseId"))).selectByIndex(1);
        lassitas();

        driver.findElement(SUBMIT_REQUEST).click();
        lassitas();
        wait.until(ExpectedConditions.urlContains("/duties"));

        // Az új kérelemhez megjelenik a törlés gomb
        WebElement delete = wait.until(ExpectedConditions.elementToBeClickable(DELETE_BUTTON));
        assertTrue(delete.isDisplayed());

        // A JavaScript megerősítő ablak elfogadása
        ((JavascriptExecutor) driver).executeScript("window.confirm = function() { return true; };");
        delete.click();
        lassitas();

        wait.until(ExpectedConditions.urlContains("/duties"));
        assertTrue(driver.getCurrentUrl().contains("/duties"),
                "A törlés után az ügyeletek oldalára kell visszatérni.");
    }

    @Test
    @Order(4)
    void orvosNemLatjaAVezetoiFunkciokat() {
        openDuties();

        assertFalse(isPresent(textContains("Jóváhagyásra váró ügyeletek")),
                "Az orvos nem láthatja a vezetői jóváhagyási szekciót.");
        assertFalse(isPresent(buttonContains("Elfogadás")), "Az orvos nem láthat elfogadás gombot.");
        assertFalse(isPresent(buttonContains("Elutasítás")), "Az orvos nem láthat elutasítás gombot.");
        assertFalse(isPresent(buttonContains("Kötelező ügyelet létrehozása")),
                "Az orvos nem hozhat létre kötelező ügyeletet.");
    }

    // ---------- Időpontok ----------

    @Test
    @Order(5)
    void orvosEllenorziABetegekAltalLefoglaltIdopontokat() {
        driver.get(BASE_URL + "/my-appointments");

        wait.until(ExpectedConditions.visibilityOfElementLocated(
                textContains("A hozzád bejelentkezett betegek időpontjai.")));
        lassitas();

        String pageText = driver.findElement(By.tagName("body")).getText();
        assertTrue(pageText.contains("Időpontok listája"), "Az időpontok listájának meg kell jelennie.");

        if (pageText.contains("Jelenleg egyetlen beteg sem foglalt hozzád időpontot.")) {
            assertTrue(driver.findElements(By.cssSelector("table")).isEmpty(),
                    "Üres foglalási lista esetén nem jelenhet meg időponttáblázat.");
        } else {
            WebElement table = wait.until(ExpectedConditions
                    .visibilityOfElementLocated(By.cssSelector("table")));

            String header = table.getText();
            for (String column : List.of("Dátum", "Időpont", "Beteg", "Szoba", "Státusz")) {
                assertTrue(header.contains(column), "A(z) " + column + " oszlopnak meg kell jelennie.");
            }

            List<WebElement> rows = table.findElements(By.xpath(".//tbody/tr"));
            assertFalse(rows.isEmpty(), "A táblázatnak legalább egy foglalási sort kell tartalmaznia.");
            for (WebElement row : rows) {
                assertTrue(row.findElements(By.xpath("./td")).size() >= 5,
                        "A sornak a dátumot, időpontot, beteget, szobát és státuszt kell tartalmaznia.");
            }
        }

        assertFalse(isPresent(buttonContains("Lemondás")),
                "Az orvos nem láthatja a beteg időpontlemondó gombját.");
    }

    // ---------- Segédmetódusok ----------

    private void openDuties() {
        driver.get(BASE_URL + "/duties");
        wait.until(ExpectedConditions.visibilityOfElementLocated(DUTY_FORM));
        lassitas();
    }

    private static By textContains(String text) {
        return By.xpath("//*[contains(normalize-space(.),'" + text + "')]");
    }

    private static By buttonContains(String text) {
        return By.xpath("//button[contains(normalize-space(.),'" + text + "')]");
    }

    private boolean isPresent(By by) {
        return !driver.findElements(by).isEmpty();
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