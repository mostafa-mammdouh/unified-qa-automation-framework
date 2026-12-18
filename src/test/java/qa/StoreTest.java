package qa;

import static org.testng.Assert.*;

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
          .setAppPackage("io.appium.android.apis")
          .setAppActivity(".ApiDemos")
      );
      else {
        ChromeOptions o = new ChromeOptions().addArguments(
          "--headless=new",
          "--disable-dev-shm-usage",
          "--window-size=1280,960"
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
      try { get("username"); } catch (org.openqa.selenium.TimeoutException e) { d.navigate().refresh(); get("username"); }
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
    s.click("shopping-cart-link");
    s.click("checkout");
    s.get("firstName").sendKeys("A");
    s.get("lastName").sendKeys("B");
    s.get("postalCode").sendKeys("0");
    s.click("continue");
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

  @Test(groups = "regression",retryAnalyzer=Retry.class)
  public void locked() throws Exception {
    Store s = new Store(DriverFactory.open(false));
    s.login("locked_out_user");
    assertTrue(s.get("error").getText().contains("locked out"));
  }

  @Test(groups = "mobile")
  public void views() throws Exception {
    WebDriver d = DriverFactory.open(true);
    new WebDriverWait(d, Duration.ofSeconds(25))
      .until(ExpectedConditions.elementToBeClickable(By.xpath("//*[@text='Views']")))
      .click();
    assertTrue(
      new WebDriverWait(d, Duration.ofSeconds(10))
        .until(
          ExpectedConditions.visibilityOfElementLocated(
            By.xpath("//*[@text='Animation']")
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
