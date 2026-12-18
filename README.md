# Unified QA automation

A single Java project checks SauceDemo checkout and Restful Booker reservations. GitHub Actions runs the Appium check on an Android 14 emulator.

## Recorded GitHub Actions run

[12 checks passed, none failed or skipped](https://github.com/mostafa-mammdouh/unified-qa-automation-framework/actions/runs/50328734558) on 2026-12-18 UTC. Job duration including setup was Web and API 37s · Android 186s.

One checkout test verifies the new tax after a shopper removes an item. Another checks that the shopper can correct a missing postal code. Appium opens Views on Android and checks for Animation and Buttons.

[CI report](report.html) · [Earlier local results](local-report.html) · [Screenshot](order.png) · [Workflow runs](https://github.com/mostafa-mammdouh/unified-qa-automation-framework/actions)

## Architecture

TestNG runs independent classes in parallel. A thread-local factory owns Selenium and Appium sessions. A listener captures failures for Allure.

```mermaid
flowchart LR
TestNG --> Factory --> Store --> SauceDemo
TestNG --> Client --> Booker
Factory --> Appium --> ApiDemos
```

## Run from repository root

Use JDK 21, Maven 3.9 and Chrome. Run mvn test -Dgroups=smoke for a quick check. The smoke group covers a checkout and a booking catalog request. For Android, start Appium with UiAutomator2 and an emulator with ApiDemos installed, then run mvn test -Dgroups=mobile. The Android job verifies the ApiDemos APK checksum, starts Appium on localhost and runs the mobile group separately. Set -Dretries=1 for a single browser timeout retry. Override -Dstore or -Dbooker only for compatible public demos. Supply the public demo login from Restful Booker documentation via BOOKER_USER and BOOKER_PASSWORD in the environment or Actions secrets. Without these values CRUD is skipped. Tests live in src/test/java/qa and the contract in src/test/resources. Use allure serve allure-results with the Allure CLI after a run.

```sh
mvn test
```

The workflow in .github/workflows runs on pushes and manual dispatch. Download its evidence artifact for that run. The checked-in report is a dated snapshot.

CI requires a complete run. A failed or skipped test fails the evidence check.
