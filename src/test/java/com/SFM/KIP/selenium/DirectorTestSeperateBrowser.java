package com.SFM.KIP.selenium;

import com.SFM.KIP.KipApplication;
import org.junit.jupiter.api.*;
import org.openqa.selenium.By;
import org.openqa.selenium.ElementClickInterceptedException;
import org.openqa.selenium.JavascriptExecutor;
import org.openqa.selenium.WebDriver;
import org.openqa.selenium.WebElement;
import org.openqa.selenium.chrome.ChromeDriver;
import org.openqa.selenium.chrome.ChromeOptions;
import org.openqa.selenium.edge.EdgeDriver;
import org.openqa.selenium.edge.EdgeOptions;
import org.openqa.selenium.support.ui.ExpectedConditions;
import org.openqa.selenium.support.ui.Select;
import org.openqa.selenium.support.ui.WebDriverWait;
import org.springframework.boot.SpringApplication;
import org.springframework.context.ConfigurableApplicationContext;

import java.time.Duration;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

@TestInstance(TestInstance.Lifecycle.PER_CLASS)
public class DirectorTestSeperateBrowser {

    private static final String BASE_URL = "http://localhost:8080";
    private static final String ADMIN_EMAIL = "admin@kip.hu";
    private static final String ADMIN_PASSWORD = "admin123";

    /** Lassítás ms-ban. 0-ra állítva teljesen kikapcsol. */
    private static final int TEST_DELAY = 500;

    private ConfigurableApplicationContext app;
    private WebDriver driver;
    private WebDriverWait wait;

    // ---------- Életciklus ----------

    /** Az app egyszer indul az egész osztályra. */
    @BeforeAll
    void startApp() {
        app = SpringApplication.run(KipApplication.class,
                "--spring.profiles.active=dev", "--server.port=8080");
        System.out.println("A KIP alkalmazás sikeresen elindult!");
    }

    @AfterAll
    void stopApp() {
        if (app != null) {
            app.close();
            System.out.println("A KIP alkalmazás sikeresen leállt!");
        }
    }

    /** Minden teszthez új Chrome ablak, belépés adminként, admin oldal megnyitása. */
    @BeforeEach
    void startBrowserAndLogin() {
        EdgeOptions options = new EdgeOptions();
        options.addArguments("--start-maximized");
        driver = new EdgeDriver(options);
        wait = new WebDriverWait(driver, Duration.ofSeconds(15));

        login();

        open("/admin");
        visible(By.cssSelector("h1"));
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

    // ---------- Dashboard ----------

    @Test
    void adminDashboard() {
        open("/admin");
        String page = driver.getPageSource();

        for (String label : new String[]{"Felhasználók száma", "Osztályok száma",
                "Szobák száma", "Specializációk száma"}) {
            assertTrue(page.contains(label), "Hiányzik: " + label);
        }
    }

    // ---------- Osztályok ----------

    @Test
    void osztalyLetrehozasaEsTorlese() {
        String name = uniqueName("TesztOsztaly");
        try {
            createDepartment(name);
            assertTrue(row(name).isDisplayed());
        } finally {
            quietly(() -> deleteRow("/admin/departments", name));
        }
    }

    @Test
    void osztalySzerkesztese() {
        String name = uniqueName("TesztOsztaly");
        String edited = name + "_Modositott";
        try {
            createDepartment(name);
            editRow("/admin/departments", name);
            type(By.id("name"), edited);
            save();

            open("/admin/departments");
            assertTrue(row(edited).isDisplayed());
        } finally {
            deleteEither("/admin/departments", edited, name);
        }
    }

    @Test
    void osztalyTorleseTiltottHaVanSzoba() {
        String department = uniqueName("TesztOsztaly");
        String room = uniqueName("TesztSzoba");
        try {
            createDepartment(department);
            createRoom(room, department);

            open("/admin/departments");
            click(By.xpath(rowXpath(department) + "//form[contains(@action,'/delete')]//button"));
            acceptAlert();

            assertTrue(visible(By.cssSelector(".alert-danger")).getText().contains("nem törölhető"),
                    "A rendszer nem tiltotta meg a szobához tartozó osztály törlését.");
            assertTrue(row(department).isDisplayed());
        } finally {
            quietly(() -> deleteRow("/admin/rooms", room));
            quietly(() -> deleteRow("/admin/departments", department));
        }
    }

    // ---------- Szobák ----------

    @Test
    void szobaLetrehozasaEsTorlese() {
        String department = uniqueName("TesztOsztaly");
        String room = uniqueName("TesztSzoba");
        try {
            createDepartment(department);
            createRoom(room, department);
            assertTrue(row(room).getText().contains(department),
                    "A szobához nem a megfelelő osztály tartozik.");

            deleteRow("/admin/rooms", room);
        } finally {
            quietly(() -> deleteRow("/admin/rooms", room));
            quietly(() -> deleteRow("/admin/departments", department));
        }
    }

    @Test
    void szobaSzerkesztese() {
        String department = uniqueName("TesztOsztaly");
        String room = uniqueName("TesztSzoba");
        String edited = room + "_Modositott";
        try {
            createDepartment(department);
            createRoom(room, department);

            editRow("/admin/rooms", room);
            type(By.id("name"), edited);
            save();

            open("/admin/rooms");
            assertTrue(row(edited).isDisplayed());
        } finally {
            deleteEither("/admin/rooms", edited, room);
            quietly(() -> deleteRow("/admin/departments", department));
        }
    }

    // ---------- Specializációk ----------

    @Test
    void specializacioLetrehozasaEsTorlese() {
        String name = uniqueName("TesztSpecializacio");
        try {
            createSpecialization(name);
            assertTrue(row(name).isDisplayed());
        } finally {
            quietly(() -> deleteRow("/admin/specializations", name));
        }
    }

    @Test
    void specializacioSzerkesztese() {
        String name = uniqueName("TesztSpecializacio");
        String edited = name + "_Modositott";
        try {
            createSpecialization(name);

            editRow("/admin/specializations", name);
            type(By.id("name"), edited);
            type(By.id("description"), "Módosított tesztleírás");
            save();

            open("/admin/specializations");
            assertTrue(row(edited).isDisplayed());
        } finally {
            deleteEither("/admin/specializations", edited, name);
        }
    }

    @Test
    void duplikaltSpecializacioNemFogadhatoEl() {
        String name = uniqueName("TesztSpecializacio");
        try {
            createSpecialization(name);

            open("/admin/specializations/new");
            type(By.id("name"), name);
            save();

            assertTrue(visible(By.cssSelector(".alert-danger")).getText().contains("már létezik"),
                    "A rendszer elfogadta a duplikált specializációt.");
        } finally {
            quietly(() -> deleteRow("/admin/specializations", name));
        }
    }

    // ---------- Felhasználók ----------

    @Test
    void felhasznaloLetrehozasaKeresseSzerkeszteseEsInaktivalasa() {
        String name = uniqueName("TesztFelhasznalo");
        String edited = name + "_Modositott";
        String email = uniqueName("teszt") + "@kip.hu";
        try {
            // Létrehozás
            createUser(name, email);
            assertTrue(row(email).getText().contains("Aktív"), "Az új felhasználó nem aktív.");

            // Keresés
            open("/admin/users");
            type(By.name("email"), email);
            click(By.xpath("//button[normalize-space()='Keresés']"));
            assertTrue(row(email).isDisplayed(),
                    "Az e-mail alapú keresés nem találta meg a felhasználót.");

            // Szerkesztés
            editRow("/admin/users", email);
            type(By.id("name"), edited);
            save();
            open("/admin/users");
            assertTrue(row(email).getText().contains(edited), "A felhasználó módosítása nem sikerült.");

            // Inaktiválás
            deactivateUser(email);
            assertTrue(row(email).getText().contains("Inaktív"),
                    "A felhasználó inaktiválása nem sikerült.");
        } finally {
            deactivateUserIfActive(email);
        }
    }

    // ---------- Létrehozó segédmetódusok ----------

    private void createDepartment(String name) {
        open("/admin/departments/new");
        type(By.id("name"), name);
        save();
        assertListed("/admin/departments", name, "Az osztály létrehozása nem sikerült.");
    }

    private void createRoom(String name, String department) {
        open("/admin/rooms/new");
        type(By.id("name"), name);
        new Select(visible(By.id("departmentId"))).selectByVisibleText(department);
        lassitas();
        save();
        assertListed("/admin/rooms", name, "A szoba létrehozása nem sikerült.");
    }

    private void createSpecialization(String name) {
        open("/admin/specializations/new");
        type(By.id("name"), name);
        type(By.id("description"), "Selenium automatikus teszt");
        save();
        assertListed("/admin/specializations", name, "A specializáció létrehozása nem sikerült.");
    }

    private void createUser(String name, String email) {
        open("/admin/users/new");
        type(By.id("name"), name);
        type(By.id("email"), email);
        type(By.id("phone"), "+36301234567");
        type(By.id("password"), "Teszt123!");
        new Select(visible(By.id("roleId"))).selectByVisibleText("USER");
        lassitas();
        save();
        assertListed("/admin/users", email, "A felhasználó létrehozása nem sikerült.");
    }

    private void assertListed(String listPath, String text, String message) {
        open(listPath);
        assertTrue(row(text).isDisplayed(), message);
    }

    // ---------- Törlés, szerkesztés, takarítás ----------

    /** Törli a sort, és megvárja, hogy eltűnjön. */
    private void deleteRow(String listPath, String text) {
        open(listPath);
        click(By.xpath(rowXpath(text) + "//form[contains(@action,'/delete')]//button"));
        acceptAlert();
        wait.until(ExpectedConditions.invisibilityOfElementLocated(By.xpath(rowXpath(text))));
        lassitas();
    }

    private void editRow(String listPath, String text) {
        open(listPath);
        click(By.xpath(rowXpath(text) + "//a[contains(@href,'/edit')]"));
    }

    private void deactivateUser(String email) {
        open("/admin/users");
        click(By.xpath(rowXpath(email) + "//form[contains(@action,'/delete')]//button"));
        acceptAlert();
        wait.until(ExpectedConditions.textToBePresentInElementLocated(
                By.xpath(rowXpath(email)), "Inaktív"));
        lassitas();
    }

    private void deactivateUserIfActive(String email) {
        quietly(() -> {
            open("/admin/users");
            String text = row(email).getText();
            if (text.contains("Aktív") && !text.contains("Inaktív")) {
                deactivateUser(email);
            }
        });
    }

    /** Először a módosított nevet próbálja törölni, ha az nincs meg, az eredetit. */
    private void deleteEither(String listPath, String edited, String original) {
        try {
            deleteRow(listPath, edited);
        } catch (Exception e) {
            quietly(() -> deleteRow(listPath, original));
        }
    }

    /** Takarításnál a hiba nem buktathatja a tesztet. */
    private void quietly(Runnable action) {
        try {
            action.run();
        } catch (Exception e) {
            System.err.println("Takarítási hiba: " + e.getMessage());
        }
    }

    // ---------- Általános segédmetódusok ----------

    private void login() {
        open("/login");
        type(By.name("email"), ADMIN_EMAIL);
        type(By.name("password"), ADMIN_PASSWORD);
        click(By.cssSelector("button[type='submit']"));
        wait.until(ExpectedConditions.urlContains("/dashboard"));
        lassitas();
    }

    private void open(String path) {
        driver.get(BASE_URL + path);
        lassitas();
    }

    private WebElement visible(By locator) {
        return wait.until(ExpectedConditions.visibilityOfElementLocated(locator));
    }

    private void type(By locator, String value) {
        WebElement element = visible(locator);
        element.clear();
        element.sendKeys(value);
        lassitas();
    }

    /** Görgetés az elemhez, kattintás; ha valami eltakarja, JavaScript-kattintás. */
    private void click(By locator) {
        WebElement element = wait.until(ExpectedConditions.presenceOfElementLocated(locator));
        ((JavascriptExecutor) driver).executeScript(
                "arguments[0].scrollIntoView({block: 'center', inline: 'center'});", element);
        wait.until(ExpectedConditions.visibilityOf(element));
        wait.until(ExpectedConditions.elementToBeClickable(element));
        try {
            element.click();
        } catch (ElementClickInterceptedException e) {
            ((JavascriptExecutor) driver).executeScript("arguments[0].click();", element);
        }
        lassitas();
    }

    private void save() {
        click(By.xpath("//button[@type='submit' and normalize-space()='Mentés']"));
    }

    private void acceptAlert() {
        wait.until(ExpectedConditions.alertIsPresent());
        driver.switchTo().alert().accept();
        lassitas();
    }

    private static String rowXpath(String text) {
        return "//table//tbody//tr[.//td[contains(normalize-space(.),'" + text + "')]]";
    }

    private WebElement row(String text) {
        return visible(By.xpath(rowXpath(text)));
    }

    private static String uniqueName(String prefix) {
        return prefix + "_" + UUID.randomUUID().toString().replace("-", "").substring(0, 10);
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