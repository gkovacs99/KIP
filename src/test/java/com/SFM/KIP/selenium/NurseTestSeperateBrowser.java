
package com.SFM.KIP.selenium;

import com.SFM.KIP.KipApplication;
import org.junit.jupiter.api.*;
import org.openqa.selenium.By;
import org.openqa.selenium.JavascriptExecutor;
import org.openqa.selenium.ElementClickInterceptedException;
import org.openqa.selenium.WebDriver;
import org.openqa.selenium.WebElement;
import org.openqa.selenium.edge.EdgeDriver;
import org.openqa.selenium.edge.EdgeOptions;
import org.openqa.selenium.support.ui.ExpectedConditions;
import org.openqa.selenium.support.ui.WebDriverWait;
import org.springframework.boot.SpringApplication;
import org.springframework.context.ConfigurableApplicationContext;

import java.time.Duration;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class NurseTestSeperateBrowser {

    private static final String BASE_URL = "http://localhost:8080";
    private static final String EMAIL = "leva@kip.hu";
    private static final String PASSWORD = "asd123";

    /** Lassítás ms-ban. 0-ra állítva teljesen kikapcsol. */
    private static final int TEST_DELAY = 800;

    private static final By DUTIES_LINK =
            By.xpath("//a[@href='/duties' and contains(normalize-space(.), 'Ügyeleteim kezelése')]");
    private static final By DELETE_FORM =
            By.cssSelector("form[action*='/duties/'][action$='/delete']");

    private ConfigurableApplicationContext app;
    private WebDriver driver;
    private WebDriverWait wait;

    // ---------- Életciklus ----------

    /** Az app egyszer indul az egész osztályra. */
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

    /** Minden teszthez új Edge ablak, belépés nővérként. */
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
        wait = new WebDriverWait(driver, Duration.ofSeconds(10));
        driver.manage().window().maximize();

        driver.get(BASE_URL + "/login");
        visible(By.name("email")).sendKeys(EMAIL);
        driver.findElement(By.name("password")).sendKeys(PASSWORD);
        driver.findElement(By.cssSelector("button[type='submit']")).click();

        wait.until(ExpectedConditions.urlContains("/dashboard"));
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
    void dashboardMegjelenikAKartyakkal() {
        assertTrue(driver.getCurrentUrl().contains("/dashboard"),
                "A nővér nem jutott el a vezérlőpultra!");
        assertTrue(driver.getPageSource().contains("Vezérlőpult"),
                "A vezérlőpult címe nem jelent meg!");

        for (String card : List.of("Közelgő időpontok", "Saját ügyeleteim", "Orvosok időpontjai")) {
            assertEquals(card, visible(By.xpath(
                    "//*[self::h5 or self::h2][contains(normalize-space(), '" + card + "')]")).getText());
        }

        assertTrue(driver.getPageSource().contains("Nincs megjeleníthető adat."),
                "Az üres időpontlista szövege nem jelent meg!");

        WebElement link = visible(DUTIES_LINK);
        assertTrue(link.getAttribute("href").endsWith("/duties"),
                "Az Ügyeleteim kezelése link nem a /duties oldalra mutat!");
    }

    @Test
    void vezetoiAdatokNemLathatok() {
        String page = driver.getPageSource();

        assertFalse(page.contains("Függőben lévő ügyeleti kérelmek"),
                "A nővér nem láthatja a vezetői ügyeleti kérelmeket!");
        assertFalse(page.contains("Összes alkalmazott"),
                "A nővér nem láthatja az összes alkalmazott kártyáját!");
    }

    @Test
    void ugyeleteimOldalMegnyilik() {
        WebElement link = visible(DUTIES_LINK);

        // Görgetés a hivatkozáshoz, a képernyő közepére
        ((JavascriptExecutor) driver).executeScript(
                "arguments[0].scrollIntoView({behavior: 'smooth', block: 'center'});",
                link
        );

        lassitas();

        // Megvárjuk, amíg a hivatkozás kattintható lesz
        wait.until(ExpectedConditions.elementToBeClickable(DUTIES_LINK));

        try {
            link.click();
        } catch (ElementClickInterceptedException e) {
            // Ha egy másik elem elfogja a kattintást, újrapróbáljuk
            ((JavascriptExecutor) driver).executeScript(
                    "arguments[0].click();",
                    link
            );
        }

        wait.until(ExpectedConditions.urlContains("/duties"));
        lassitas();

        assertTrue(driver.getCurrentUrl().contains("/duties"),
                "Az Ügyeleteim oldal nem nyílt meg!");
    }

    @Test
    void nurseNemTorolhetUgyeletet() {
        driver.get(BASE_URL + "/duties");
        wait.until(ExpectedConditions.urlContains("/duties"));
        lassitas();

        // Ha nincs törölhető (függőben lévő, nem kötelező) ügyelet, a teszt kimarad.
        List<WebElement> forms = driver.findElements(DELETE_FORM);
        Assumptions.assumeTrue(!forms.isEmpty(),
                "Nincs PENDING és nem kötelező ügyelet a nővér listájában.");

        WebElement form = forms.get(0);
        String action = form.getAttribute("action");
        String rowText = rowOf(form).getText();
        assertTrue(rowText.contains("Jóváhagyásra vár"),
                "A törlési kísérlet előtt az ügyeletnek függőben kell lennie.");

        form.findElement(By.cssSelector("button[type='submit']")).click();
        lassitas();
        wait.until(ExpectedConditions.alertIsPresent()).accept();
        lassitas();

        // A backendnek el kell utasítania a törlést
        WebElement error = visible(By.xpath(
                "//*[contains(normalize-space(.), 'Ezt az ügyeletet nem törölheted.')]"));
        assertTrue(error.getText().contains("Ezt az ügyeletet nem törölheted."),
                "A rendszernek el kell utasítania a nővér törlési kísérletét!");

        // Az ügyeletnek meg kell maradnia
        boolean stillExists = driver.findElements(DELETE_FORM).stream()
                .anyMatch(f -> action.equals(f.getAttribute("action"))
                        && rowText.equals(rowOf(f).getText()));
        assertTrue(stillExists, "A nővér törlési kísérlete után az ügyeletnek meg kell maradnia!");
    }

    // ---------- Segédmetódusok ----------

    private WebElement visible(By locator) {
        WebElement element = wait.until(ExpectedConditions.visibilityOfElementLocated(locator));
        lassitas();
        return element;
    }

    private static WebElement rowOf(WebElement form) {
        return form.findElement(By.xpath("./ancestor::tr"));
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
