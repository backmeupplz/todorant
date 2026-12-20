import XCTest

/// QA flows against a local backend. Each test is independent; run one with -only-testing:UITests/QA/<name>.
final class QA: TodorantUITest {
    /// Sign up by email in the UI, add todos, complete one
    func testSignupAndTodos() {
        launch()
        tab("Settings")
        shot("01-settings-anon")
        tap(button("Login"))
        let email = app.textFields["email"]
        tap(email)
        email.typeText(env["EMAIL"] ?? "qa+ui\(Int(Date().timeIntervalSince1970))@example.com")
        tap(app.secureTextFields["password"])
        app.secureTextFields["password"].typeText("password123")
        shot("02-login")
        tap(button("Create account"))
        dismissSavePassword()
        wait(button("Logout"), timeout: 30)
        shot("03-settings-user")
        tab("Current")
        tap(app.buttons["plus"])
        addTodo("Buy oat milk #groceries")
        tap(app.buttons["plus"])
        addTodo("Call the dentist", frog: true)
        wait(containing("Call the dentist"))
        shot("04-current")
        // The frog goes first; completing it shows the next one
        tap(button("Completed"))
        wait(containing("Buy oat milk"))
        shot("05-current-after-complete")
        tab("Planning")
        shot("06-planning")
        tap(app.segmentedControls.buttons["Completed"])
        wait(containing("Call the dentist"))
        shot("07-completed")
    }

    /// Send feedback… from Current's toolbar and the login screen, signed out. The simulator has no Mail, so each tap ends
    /// in the copy toast; no backend needed.
    func testFeedback() {
        launch()
        let feedback = button("Send feedback…")
        let toast = containing("No mail app opened")
        wait(feedback)
        shot("20-current")
        tap(feedback)
        wait(toast)
        shot("21-current-copied")
        // The next tap has to bring up a toast of its own
        let gone = XCTNSPredicateExpectation(predicate: NSPredicate(format: "exists == false"), object: toast)
        XCTAssertEqual(XCTWaiter.wait(for: [gone], timeout: 10), .completed)
        tab("Settings")
        tap(button("Login"))
        wait(app.textFields["email"])
        scrollTap(feedback)
        wait(toast)
        shot("22-login-copied")
    }

    /// Another device's edits arrive live; edits made while the server is down go out when it's back
    func testLiveAndOffline() {
        launch(token: env["TOKEN"])
        wait(text("To infinity!"), timeout: 30)
        let today = todayString()
        let id = String(format: "%08x", Int(Date().timeIntervalSince1970)) + "0000000000000001"
        rest("POST", "/v2/todos", ["id": id, "text": "Live from another device", "monthAndYear": String(today.prefix(7)), "date": String(today.suffix(2)), "order": 0])
        wait(containing("Live from another device"), timeout: 10)
        shot("10-live-added")
        rest("PATCH", "/v2/todos/\(id)", ["text": "Edited on the web"])
        wait(containing("Edited on the web"), timeout: 10)
        shot("11-live-edited")
        handshake("need-offline", "offline")
        sleep(3)
        tap(button("Completed"))
        tap(app.buttons["plus"])
        addTodo("Written offline")
        wait(containing("Written offline"))
        shot("12-offline")
        handshake("need-online", "online")
        let deadline = Date().addingTimeInterval(60)
        var synced = false
        while Date() < deadline && !synced {
            let done = (rest("GET", "/v2/todos?completed=true") as? [String: Any])?["todos"] as? [[String: Any]] ?? []
            let open = (rest("GET", "/v2/todos") as? [String: Any])?["todos"] as? [[String: Any]] ?? []
            synced = done.contains { $0["id"] as? String == id } && open.contains { $0["text"] as? String == "Written offline" }
            if !synced { sleep(2) }
        }
        XCTAssertTrue(synced, "offline edits reached the server")
        shot("13-online")
    }

    /// Turns encryption on; texts go out in the crypto-js format (the shell checks them with openssl) and
    /// a text encrypted by openssl shows decrypted
    func testEncryption() {
        launch(token: env["TOKEN"])
        wait(text("To infinity!"), timeout: 30)
        tab("Settings")
        scrollTap(button("Security"))
        app.switches["Encrypt todos"].firstMatch.switches.firstMatch.tap()
        tap(app.secureTextFields["encryptionPassword"])
        app.typeText("correct horse")
        tap(app.secureTextFields["encryptionPasswordRepeat"])
        app.typeText("correct horse")
        shot("20-security")
        tap(button("Save"))
        tap(app.alerts.buttons["Save"])
        tap(app.alerts.buttons["OK"])
        app.navigationBars.buttons.firstMatch.tap()
        tab("Current")
        tap(app.buttons["plus"])
        addTodo("Secret plan #private")
        wait(containing("Secret plan"))
        let today = todayString()
        rest("POST", "/v2/todos", ["text": env["ENC_TEXT"] ?? "", "encrypted": true, "monthAndYear": String(today.prefix(7)), "date": String(today.suffix(2)), "order": 5])
        tab("Planning")
        wait(containing("Encrypted by openssl"), timeout: 10)
        shot("21-encrypted-planning")
    }

    /// Overdue todos lock the Current tab until they're replanned; delegation both ways
    func testPlanningAndDelegation() {
        launch(token: env["TOKEN"])
        wait(containing("Looks like you have some planning to do"), timeout: 30)
        XCTAssertFalse(app.tabBars.buttons["Current"].exists, "Current is hidden while planning is required")
        shot("30-planning-required")
        tap(containing("Renew passport"))
        tap(button("Edit todo"))
        pickDay(todayString())
        tap(app.buttons["saveTodos"])
        wait(app.tabBars.buttons["Current"], timeout: 10)
        tab("Current")
        wait(containing("Renew passport"))
        shot("31-replanned")

        tab("Delegation")
        wait(containing("Review the slides"), timeout: 10)
        shot("32-inbox")
        tap(button("Accept"))
        tab("Planning")
        wait(containing("Review the slides"), timeout: 10)
        tab("Current")

        tap(app.buttons["plus"])
        addTodo("Prepare the budget", save: false)
        tap(button("More..."))
        tap(button("Delegate"))
        tap(app.buttons[env["NAME_B"] ?? "qa-b"].firstMatch)
        tap(app.buttons["saveTodos"])
        tab("Delegation")
        tap(app.segmentedControls.buttons["By me"])
        wait(containing("Prepare the budget"), timeout: 10)
        shot("33-by-me")
    }

    /// Dark mode, server switch (invalid, other server, back) and account deletion
    func testSettingsServerAndDeletion() {
        launch(token: env["TOKEN"])
        wait(containing("Settings flow todo"), timeout: 30)
        tab("Settings")
        scrollTap(app.buttons.matching(NSPredicate(format: "label BEGINSWITH %@", "Color mode")).firstMatch)
        tap(button("Dark"))
        tab("Current")
        shot("50-dark-current")
        tab("Settings")
        scrollTap(app.buttons.matching(NSPredicate(format: "label BEGINSWITH %@", "Color mode")).firstMatch)
        tap(button("Light"))
        app.swipeDown(); app.swipeDown()
        // An invalid address is refused
        tap(app.buttons.matching(NSPredicate(format: "label BEGINSWITH %@", "Server")).firstMatch)
        let field = app.textFields["serverField"]
        clearAndType(field, "not a server!")
        tap(button("Save"))
        wait(app.alerts.firstMatch)
        shot("51-server-invalid")
        app.alerts.buttons["OK"].tap()
        // Another server signs out
        clearAndType(field, "todo.example.com")
        tap(button("Save"))
        tap(app.alerts.buttons["Logout"])
        wait(containing("todo.example.com"))
        wait(button("Login"))
        shot("52-server-changed")
        // Blank goes back to the default (here: the API launch argument)
        tap(app.buttons.matching(NSPredicate(format: "label BEGINSWITH %@", "Server")).firstMatch)
        clearAndType(field, "")
        tap(button("Save"))
        wait(containing("localhost:3310"))
        // Delete account
        app.terminate()
        launch(token: env["TOKEN"])
        tab("Settings")
        wait(button("Logout"), timeout: 30)
        tap(button("Delete account"))
        tap(app.alerts.buttons["Delete account"])
        wait(button("Login"), timeout: 15)
        shot("53-deleted")
        let me = rest("POST", "/v2/sync", ["since": 0]) as? [String: Any]
        XCTAssertNil(me?["todos"], "the token no longer works")
    }
}
