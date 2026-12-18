package qa;

import static org.testng.Assert.*;

import io.appium.java_client.AppiumBy;
import io.appium.java_client.android.*;
import io.appium.java_client.android.options.UiAutomator2Options;
import io.qameta.allure.Allure;
import java.io.*;
import java.net.URI;
import java.time.Duration;
import org.openqa.selenium.*;
import org.openqa.selenium.chrome.*;
import org.openqa.selenium.support.ui.*;
import org.testng.*;
import org.testng.annotations.*;

@Listeners(StoreTest.Events.class)
public class StoreTest {

  static ThreadLocal<WebDriver> drivers = new ThreadLocal<>();

  static class DriverFactory {

    static WebDriver open(boolean mobile) throws Exception {
      WebDriver driver;
      if (mobile) driver = new AndroidDriver(
        URI.create(
          System.getProperty("appium", "http://localhost:4723")
        ).toURL(),
        new UiAutomator2Options()
          .setAutoGrantPermissions(true)
          .setAppPackage("io.appium.android.apis")
          .setAppActivity(".ApiDemos")
      );
      else {
        ChromeOptions o = new ChromeOptions().addArguments(
          "--headless=new",
          "--disable-dev-shm-usage",
          "--window-size=1280,960"
        );
        // A fresh browser profile should not prompt to save public demo logins.
        o.setExperimentalOption(
          "prefs",
          java.util.Map.of(
            "credentials_enable_service",
            false,
            "profile.password_manager_enabled",
            false,
            "profile.password_manager_leak_detection",
            false
          )
        );
        if (System.getenv("CHROME_BIN") != null) o.setBinary(
          System.getenv("CHROME_BIN")
        );
        if (System.getenv("TEST_PROXY") != null) o.addArguments(
          "--proxy-server=" + System.getenv("TEST_PROXY"),
          "--no-sandbox"
        ).setAcceptInsecureCerts(true);
        driver = new ChromeDriver(o);
      }
      drivers.set(driver);
      return driver;
    }
  }

  public static class Events implements ITestListener {

    public void onTestStart(ITestResult r) {
      System.out.println("Running " + r.getName());
    }

    public void onTestFailure(ITestResult r) {
      if (drivers.get() instanceof AndroidDriver phone) {
        System.out.println(
          "Android screen: " +
            phone.getCurrentPackage() +
            " " +
            phone.currentActivity()
        );
        if (
          "io.appium.android.apis".equals(phone.getCurrentPackage())
        ) System.out.println(
          phone
            .findElements(By.className("android.widget.TextView"))
            .stream()
            .map(WebElement::getText)
            .toList()
        );
      } else if (drivers.get() != null) {
        System.out.println(
          "Browser path: " + URI.create(drivers.get().getCurrentUrl()).getPath()
        );
      }
      if (drivers.get() instanceof TakesScreenshot d) Allure.addAttachment(
        "Failure",
        "image/png",
        new ByteArrayInputStream(d.getScreenshotAs(OutputType.BYTES)),
        ".png"
      );
    }
  }

  public static class Retry implements IRetryAnalyzer {

    int count;

    public boolean retry(ITestResult r) {
      return (
        r.getThrowable() instanceof org.openqa.selenium.TimeoutException &&
        count++ < Integer.getInteger("retries", 0)
      );
    }
  }

  @AfterMethod(alwaysRun = true)
  public void close() {
    try {
      if (drivers.get() != null) drivers.get().quit();
    } finally {
      drivers.remove();
    }
  }

  record Store(WebDriver d) {
    WebElement get(String id) {
      return new WebDriverWait(d, Duration.ofSeconds(25)).until(
        ExpectedConditions.elementToBeClickable(
          By.cssSelector("[data-test='" + id + "']")
        )
      );
    }

    void click(String id) {
      get(id).click();
    }

    void login(String user) {
      d.get(System.getProperty("store", "https://www.saucedemo.com/"));
      try {
        get("username");
      } catch (org.openqa.selenium.TimeoutException e) {
        d.navigate().refresh();
        get("username");
      }
      String password = d
        .findElement(By.className("login_password"))
        .getText()
        .split("\n")[1];
      get("username").sendKeys(user);
      get("password").sendKeys(password);
      click("login-button");
    }
  }

  @Test(groups = { "smoke", "regression" }, retryAnalyzer = Retry.class)
  public void purchase() throws Exception {
    Store s = new Store(DriverFactory.open(false));
    s.login("standard_user");
    s.click("add-to-cart-sauce-labs-backpack");
    WebDriverWait wait = new WebDriverWait(s.d(), Duration.ofSeconds(15));
    wait.until(
      ExpectedConditions.textToBe(
        By.cssSelector("[data-test='shopping-cart-badge']"),
        "1"
      )
    );
    s.click("shopping-cart-link");
    wait.until(ExpectedConditions.urlContains("/cart.html"));
    wait.until(
      ExpectedConditions.textToBe(
        By.cssSelector("[data-test='inventory-item-name']"),
        "Sauce Labs Backpack"
      )
    );
    s.click("checkout");
    enterShippingDetails(s);
    assertTrue(s.get("total-label").getText().contains("32.39"));
    s.click("finish");
    assertEquals(
      s.get("complete-header").getText(),
      "Thank you for your order!"
    );
    java.nio.file.Files.write(
      java.nio.file.Path.of("target/order.png"),
      ((TakesScreenshot) s.d()).getScreenshotAs(OutputType.BYTES)
    );
  }

  @Test(groups = "regression", retryAnalyzer = Retry.class)
  public void locked() throws Exception {
    Store s = new Store(DriverFactory.open(false));
    s.login("locked_out_user");
    assertTrue(s.get("error").getText().contains("locked out"));
  }

  private void enterShippingDetails(Store s) {
    s.get("firstName").sendKeys("A");
    s.get("lastName").sendKeys("B");
    s.get("postalCode").sendKeys("0");
    s.click("continue");
  }

  @Test(groups = "regression", retryAnalyzer = Retry.class)
  public void removedItemExcludedFromTotal() throws Exception {
    Store s = new Store(DriverFactory.open(false));
    s.login("standard_user");
    s.click("add-to-cart-sauce-labs-backpack");
    s.click("add-to-cart-sauce-labs-bike-light");
    s.click("shopping-cart-link");
    assertEquals(s.get("shopping-cart-badge").getText(), "2");
    s.click("remove-sauce-labs-bike-light");
    assertEquals(s.get("shopping-cart-badge").getText(), "1");
    s.click("checkout");
    enterShippingDetails(s);
    assertEquals(s.get("inventory-item-name").getText(), "Sauce Labs Backpack");
    assertEquals(
      s
        .d()
        .findElements(By.cssSelector("[data-test='inventory-item-name']"))
        .size(),
      1
    );
    assertEquals(s.get("subtotal-label").getText(), "Item total: $29.99");
    assertEquals(s.get("tax-label").getText(), "Tax: $2.40");
    assertEquals(s.get("total-label").getText(), "Total: $32.39");
  }

  @Test(groups = "regression", retryAnalyzer = Retry.class)
  public void missingPostalCodeBlocksCheckout() throws Exception {
    Store s = new Store(DriverFactory.open(false));
    s.login("standard_user");
    s.click("add-to-cart-sauce-labs-backpack");
    s.click("shopping-cart-link");
    s.click("checkout");
    s.get("firstName").sendKeys("A");
    s.get("lastName").sendKeys("B");
    s.click("continue");
    assertEquals(s.get("error").getText(), "Error: Postal Code is required");
    s.get("postalCode").sendKeys("12345");
    s.click("continue");
    assertEquals(s.get("title").getText(), "Checkout: Overview");
    assertEquals(s.get("inventory-item-name").getText(), "Sauce Labs Backpack");
  }

  @Test(groups = "mobile")
  public void views() throws Exception {
    AndroidDriver d = (AndroidDriver) DriverFactory.open(true);
    WebDriverWait wait = new WebDriverWait(d, Duration.ofSeconds(25));
    // On a cold CI boot, Pixel Launcher can cover ApiDemos with a system
    // dialog. Choose Wait only for the launcher, never for the app under test.
    By launcherDialog = AppiumBy.androidUIAutomator(
      "new UiSelector().packageName(\"android\").text(\"Pixel Launcher isn't responding\")"
    );
    By waitButton = By.id("android:id/aerr_wait");
    var rootList = ExpectedConditions.visibilityOfElementLocated(
      By.className("android.widget.ListView")
    );
    wait.until(driver -> {
      if (!driver.findElements(launcherDialog).isEmpty()) {
        var buttons = driver.findElements(waitButton);
        if (!buttons.isEmpty()) {
          System.out.println(
            "Waiting for Pixel Launcher during emulator startup"
          );
          buttons.get(0).click();
        }
        return false;
      }
      return rootList.apply(driver) != null;
    });
    // Views sits near the bottom of the root list on smaller screens.
    By views = AppiumBy.androidUIAutomator(
      "new UiScrollable(new UiSelector().className(\"android.widget.ListView\")).scrollIntoView(new UiSelector().text(\"Views\"))"
    );
    wait.until(ExpectedConditions.elementToBeClickable(views)).click();
    wait.until(
      ExpectedConditions.invisibilityOfElementLocated(
        AppiumBy.accessibilityId("Views")
      )
    );
    assertTrue(
      wait
        .until(
          ExpectedConditions.visibilityOfElementLocated(
            AppiumBy.accessibilityId("Animation")
          )
        )
        .isDisplayed()
    );
    assertTrue(
      wait
        .until(
          ExpectedConditions.visibilityOfElementLocated(
            AppiumBy.accessibilityId("Buttons")
          )
        )
        .isDisplayed()
    );
    java.nio.file.Files.write(
      java.nio.file.Path.of("target/views.png"),
      ((TakesScreenshot) d).getScreenshotAs(OutputType.BYTES)
    );
  }
}
