package qa;

import static io.restassured.RestAssured.*;
import static org.hamcrest.Matchers.*;
import static org.testng.Assert.*;

import io.restassured.builder.*;
import io.restassured.module.jsv.JsonSchemaValidator;
import io.restassured.specification.*;
import java.util.*;
import org.testng.annotations.*;

public class BookingTest {

  record Dates(String checkin, String checkout) {}

  record Booking(
    String firstname,
    String lastname,
    int totalprice,
    boolean depositpaid,
    Dates bookingdates,
    String additionalneeds
  ) {}

  static class Client {

    RequestSpecification request() {
      var b = new RequestSpecBuilder()
        .setBaseUri(
          System.getProperty("booker", "https://restful-booker.herokuapp.com")
        )
        .setContentType("application/json");
      if (System.getenv("TEST_PROXY") != null) b.setProxy(
        java.net.URI.create(System.getenv("TEST_PROXY")).getHost(),
        java.net.URI.create(System.getenv("TEST_PROXY")).getPort()
      ).setRelaxedHTTPSValidation();
      return given().spec(b.build());
    }

    ResponseSpecification status(int code) {
      return new ResponseSpecBuilder()
        .expectStatusCode(code)
        .expectResponseTime(lessThan(15000L))
        .build();
    }

    String token() {
      return request()
        .body(
          Map.of(
            "username",
            System.getenv("BOOKER_USER"),
            "password",
            System.getenv("BOOKER_PASSWORD")
          )
        )
        .post("/auth")
        .then()
        .spec(status(200))
        .body("token", notNullValue())
        .extract()
        .path("token");
    }

    Booking read(int id) {
      return request()
        .get("/booking/" + id)
        .then()
        .spec(status(200))
        .body(JsonSchemaValidator.matchesJsonSchemaInClasspath("booking.json"))
        .extract()
        .as(Booking.class);
    }
  }

  Client api = new Client();

  @Test(groups = { "smoke", "regression" })
  public void catalog() {
    api
      .request()
      .get("/booking")
      .then()
      .spec(api.status(200))
      .body("[0].bookingid", instanceOf(Integer.class));
  }

  @Test(groups = "regression")
  public void missing() {
    api.request().get("/booking/0").then().spec(api.status(404));
  }

  @Test(groups = "regression")
  public void denied() {
    api
      .request()
      .body(
        Map.of("username", "invalid", "password", UUID.randomUUID().toString())
      )
      .post("/auth")
      .then()
      .spec(api.status(200))
      .body("reason", equalTo("Bad credentials"));
  }

  @DataProvider
  public Object[][] prices() {
    return new Object[][] { { 0 }, { 1 }, { 275 } };
  }

  @Test(groups = "regression", dataProvider = "prices")
  public void roundTrip(int price) {
    withBooking(price, (id, token, original) -> {
      var update = new Booking(
        original.firstname(),
        original.lastname(),
        price + 1,
        original.depositpaid(),
        original.bookingdates(),
        "Coffee"
      );
      api
        .request()
        .cookie("token", token)
        .body(update)
        .put("/booking/" + id)
        .then()
        .spec(api.status(200));
      assertEquals(api.read(id), update);
    });
  }

  @Test(groups = "regression")
  public void changeRequestKeepsPriceAndDates() {
    withBooking(275, (id, token, original) -> {
      var expected = new Booking(
        original.firstname(),
        original.lastname(),
        original.totalprice(),
        original.depositpaid(),
        original.bookingdates(),
        "Breakfast"
      );
      Booking response = api
        .request()
        .cookie("token", token)
        .body(Map.of("additionalneeds", expected.additionalneeds()))
        .patch("/booking/" + id)
        .then()
        .spec(api.status(200))
        .extract()
        .as(Booking.class);
      assertEquals(response, expected, "PATCH response");
      assertEquals(api.read(id), expected, "Saved booking");
    });
  }

  @FunctionalInterface
  interface BookingCheck {
    void verify(int id, String token, Booking original);
  }

  private void withBooking(int price, BookingCheck check) {
    if (
      java.util.Objects.toString(
        System.getenv("BOOKER_PASSWORD"),
        ""
      ).isBlank() ||
      java.util.Objects.toString(System.getenv("BOOKER_USER"), "").isBlank()
    ) throw new org.testng.SkipException("Demo login required");
    String token = api.token(),
      key = "QA" + UUID.randomUUID();
    var dates = new Dates("2027-01-01", "2027-01-02");
    var original = new Booking(key, "Demo", price, true, dates, "Tea");
    int id = api
      .request()
      .body(original)
      .post("/booking")
      .then()
      .spec(api.status(200))
      .extract()
      .path("bookingid");
    try {
      assertEquals(api.read(id), original);
      check.verify(id, token, original);
    } finally {
      if (key.equals(api.read(id).firstname())) api
        .request()
        .cookie("token", token)
        .delete("/booking/" + id)
        .then()
        .spec(api.status(201));
    }
    api
      .request()
      .get("/booking/" + id)
      .then()
      .spec(api.status(404));
  }
}
