import XCTest

/// Captures a complete set of screenshots across every iOS screen & sheet
/// for the Voi UI Atlas review board.
///
/// Controlled via environment variables:
///   - VOI_ATLAS_OUT_DIR: directory where `<screen-id>.png` files are written
///   - VOI_UI_TEST_LANGUAGE: "vi" or "en" (default: "vi")
///   - VOI_UI_TEST_THEME: "light" or "dark" (default: "light")
///   - VOI_API_BASE_URL: API base URL (default: "http://127.0.0.1:43187/v1")
@MainActor
final class ScreenAtlasUITests: VoiUITestCase {
    private var outputDir: URL!
    private var language: String = "vi"
    private var theme: String = "light"

    override func setUpWithError() throws {
        // Keep capturing remaining screens even if an individual optional sheet fails.
        continueAfterFailure = true
        let env = ProcessInfo.processInfo.environment
        let path = env["VOI_ATLAS_OUT_DIR"] ?? "/tmp/voi-atlas-ios"
        outputDir = URL(fileURLWithPath: path, isDirectory: true)
        try FileManager.default.createDirectory(at: outputDir, withIntermediateDirectories: true)
        language = env["VOI_UI_TEST_LANGUAGE"] ?? "vi"
        theme = env["VOI_UI_TEST_THEME"] ?? "light"
    }

    func testCaptureAllScreens() {
        captureAuthAndOnboarding()
        captureHostFlows()
        capturePlayerFlows()
    }

    // MARK: - Flows

    private func captureAuthAndOnboarding() {
        launchAtlas(autoLogin: false, skipOnboarding: false, reset: true, account: .host)
        if query(A11y.Onboarding.next).waitForExistence(timeout: 10) {
            settle(0.4)
            snap("onboarding")
        }

        launchAtlas(autoLogin: false, skipOnboarding: true, reset: true, account: .host)
        if query(A11y.Login.dev).waitForExistence(timeout: 10) {
            settle(0.4)
            snap("login")
        }
    }

    private func captureHostFlows() {
        launchAtlas(autoLogin: true, skipOnboarding: true, reset: true, account: .host)
        guard waitForAtlasHome() else { return }

        // 1. Home Upcoming
        let seedCard = query(A11y.Home.card(A11y.Seed.sessionId))
        _ = seedCard.waitForExistence(timeout: 15)
        settle(0.6)
        snap("home-upcoming")

        // 2. Filter sheet & Past sessions (handles iOS 26/27 Liquid Glass toolbar overflow `•••`)
        if tapHomeAction(A11y.Home.filter, menuLabels: ["Filter", "Bộ lọc"]) {
            _ = query(A11y.Filter.done).waitForExistence(timeout: 6)
            settle(0.4)
            snap("home-filter")

            if safeTap(A11y.Filter.past) {
                _ = safeTap(A11y.Filter.done)
                _ = query(A11y.Home.card(A11y.Seed.pastSessionId)).waitForExistence(timeout: 10)
                settle(0.5)
                snap("home-past")

                if tapHomeAction(A11y.Home.filter, menuLabels: ["Filter", "Bộ lọc"]) {
                    _ = safeTap(A11y.Filter.upcoming)
                    _ = safeTap(A11y.Filter.done)
                    _ = query(A11y.Home.card(A11y.Seed.sessionId)).waitForExistence(timeout: 10)
                }
            } else {
                _ = safeTap(A11y.Filter.done)
            }
        }

        // 3. Map Browse sheet
        if tapHomeAction(A11y.Home.map, menuLabels: ["Map", "Bản đồ"]) {
            _ = query(A11y.Map.done).waitForExistence(timeout: 8)
            settle(1.2)
            snap("map")
            if !safeTap(A11y.Map.done) {
                dismissSheetFallback()
            }
        }

        // 4. Create Session sheet
        if safeTap(A11y.Home.create) {
            _ = query(A11y.Create.title).waitForExistence(timeout: 8)
            settle(0.4)
            snap("session-create")
            if !safeTap(A11y.Create.cancel) {
                dismissSheetFallback()
            }
        }

        // 5. Session Detail (Host) + Sub-screens & Sheets (run before People overlay)
        if openSeedSessionSafe() {
            // Ensure host has joined so Rate Players + full cost/attendance render.
            let joinBtn = query(A11y.Session.join)
            if joinBtn.waitForExistence(timeout: 5) {
                joinBtn.tap()
                settle(0.8)
            }
            snap("session-detail-host")

            // Share QR sheet via More menu
            if safeTap(A11y.Session.more) {
                settle(0.3)
                if tapAnyButton([A11y.Session.share, "QR: join session", "QR: tham gia buổi"]) {
                    _ = query(A11y.Share.qr).waitForExistence(timeout: 6)
                    settle(0.5)
                    snap("session-share")
                    dismissSheetFallback()
                } else {
                    dismissMenuFallback()
                }
            }

            // Edit Session sheet via More menu
            if safeTap(A11y.Session.more) {
                settle(0.3)
                if tapAnyButton([A11y.Session.edit, "Sửa", "Edit"]) {
                    _ = query(A11y.Create.title).waitForExistence(timeout: 8)
                    settle(0.5)
                    snap("session-edit")
                    if !safeTap(A11y.Create.cancel) {
                        dismissSheetFallback()
                    }
                } else {
                    dismissMenuFallback()
                }
            }

            // Scroll lower to capture Cost Split / Lineup / Attendance / Waitlist
            app.swipeUp()
            settle(0.4)
            snap("session-detail-host-lower")

            // Lineup Board
            let lineupBtn = query(A11y.Session.lineupEdit)
            reveal(lineupBtn, swipes: 4)
            if lineupBtn.waitForExistence(timeout: 4) && lineupBtn.isHittable {
                lineupBtn.tap()
                _ = query(A11y.Lineup.player("An")).waitForExistence(timeout: 6)
                settle(0.5)
                snap("session-lineup")
                popNavigation()
            }

            // Add Score sheet
            let scoreBtn = query(A11y.Session.addScore)
            reveal(scoreBtn, swipes: 5)
            if scoreBtn.waitForExistence(timeout: 4) && scoreBtn.isHittable {
                scoreBtn.tap()
                _ = query(A11y.Score.save).waitForExistence(timeout: 6)
                settle(0.4)
                snap("session-score")
                if !safeTap(A11y.Score.cancel) {
                    dismissSheetFallback()
                }
            }

            // Write Review sheet
            let rateBtn = query(A11y.Session.rate("An"))
            reveal(rateBtn, swipes: 5)
            if rateBtn.waitForExistence(timeout: 4) && rateBtn.isHittable {
                rateBtn.tap()
                _ = query(A11y.Review.submit).waitForExistence(timeout: 6)
                settle(0.4)
                snap("session-review")
                if !safeTap(A11y.Review.cancel) {
                    dismissSheetFallback()
                }
            }

            popNavigation()
        }

        // 6. People (Hosts / Players / Person Detail)
        if safeTap(A11y.Home.hosts) {
            _ = query(A11y.People.close).waitForExistence(timeout: 6)
            settle(0.5)
            snap("people-hosts")
            _ = safeTap(A11y.People.close)
        }

        if safeTap(A11y.Home.players) {
            _ = query(A11y.People.close).waitForExistence(timeout: 6)
            settle(0.5)
            snap("people-players")

            let anRow = query(A11y.People.row("An"))
            if anRow.waitForExistence(timeout: 5) {
                anRow.tap()
                _ = query(A11y.People.follow).waitForExistence(timeout: 6)
                settle(0.5)
                snap("person-detail")
                popNavigation()
            }
            _ = safeTap(A11y.People.close)
        }

        // 7. Messages & Chat Room
        if selectTab(index: 1, names: ["Messages", "Tin nhắn"]) {
            _ = query(A11y.Messages.group(A11y.Seed.groupId)).waitForExistence(timeout: 10)
            settle(0.5)
            snap("messages-list")

            if safeTap(A11y.Messages.group(A11y.Seed.groupId)) {
                _ = chatComposer().waitForExistence(timeout: 8)
                settle(0.5)
                snap("chat-room")
                popNavigation()
            }
        }

        // 8. Alerts & Invite sheet
        if selectTab(index: 2, names: ["Thông báo", "Alerts"]) {
            _ = query(A11y.Alerts.openInvite).waitForExistence(timeout: 8)
            settle(0.5)
            snap("alerts")

            if safeTap(A11y.Alerts.openInvite) {
                let tokenField = query(A11y.Invite.token)
                if tokenField.waitForExistence(timeout: 8) {
                    tokenField.tap()
                    tokenField.typeText(A11y.Seed.inviteToken)
                    _ = safeTap(A11y.Invite.lookup)
                    _ = app.staticTexts[A11y.Seed.sessionTitle].waitForExistence(timeout: 10)
                    settle(0.5)
                    snap("invite")
                }
                if !safeTap(A11y.Invite.done) {
                    dismissSheetFallback()
                }
            }
        }

        // 9. Profile, Manage Events, Settings
        if selectTab(index: 3, names: ["Hồ sơ", "Profile"]) {
            _ = query(A11y.Profile.displayName).waitForExistence(timeout: 8)
            settle(0.5)
            snap("profile")

            if safeTap(A11y.Profile.manageEvents) {
                settle(0.6)
                snap("manage-events")
                popNavigation()
            }

            let settingsBtn = query(A11y.Profile.settings)
            reveal(settingsBtn, swipes: 4)
            if settingsBtn.waitForExistence(timeout: 6) {
                settingsBtn.tap()
                _ = query(A11y.Settings.signOut).waitForExistence(timeout: 8)
                settle(0.5)
                snap("settings")
                popNavigation()
            }
        }
    }

    private func capturePlayerFlows() {
        launchAtlas(autoLogin: true, skipOnboarding: true, reset: true, account: .player)
        guard waitForAtlasHome() else { return }

        if openSeedSessionSafe() {
            settle(0.6)
            snap("session-detail-player")

            // Gently scroll Cost split above the floating iOS 26+ tab bar
            let payBtn = query(A11y.Session.pay)
            for _ in 0..<4 {
                if payBtn.exists && payBtn.isHittable { break }
                let start = app.coordinate(withNormalizedOffset: CGVector(dx: 0.5, dy: 0.72))
                let end = app.coordinate(withNormalizedOffset: CGVector(dx: 0.5, dy: 0.35))
                start.press(forDuration: 0.05, thenDragTo: end)
                settle(0.35)
            }
            if payBtn.waitForExistence(timeout: 4) {
                if payBtn.isHittable {
                    payBtn.tap()
                } else {
                    payBtn.coordinate(withNormalizedOffset: CGVector(dx: 0.5, dy: 0.5)).tap()
                }
                _ = query(A11y.Payment.paid).waitForExistence(timeout: 8)
                settle(0.5)
                snap("session-payment")
                if !safeTap(A11y.Payment.cancel) {
                    dismissSheetFallback()
                }
            }
        }
    }

    // MARK: - Helpers

    private func launchAtlas(
        autoLogin: Bool,
        skipOnboarding: Bool,
        reset: Bool,
        account: Account
    ) {
        let appleLang = language == "vi" ? "(vi)" : "(en)"
        let appleLocale = language == "vi" ? "vi_VN" : "en_US"
        var args = [
            "-UITesting",
            "-UITestDisableAnimations",
            "-AppleLanguages", appleLang,
            "-AppleLocale", appleLocale
        ]
        if reset { args.append("-UITestReset") }
        if skipOnboarding { args.append("-UITestSkipOnboarding") }
        if autoLogin { args.append("-UITestAutoLogin") }

        app.launchArguments = args
        let env = ProcessInfo.processInfo.environment
        app.launchEnvironment["VOI_API_BASE_URL"] = env["VOI_API_BASE_URL"] ?? "http://127.0.0.1:43187/v1"
        app.launchEnvironment["VOI_UI_TEST_EMAIL"] = account.email
        app.launchEnvironment["VOI_UI_TEST_NAME"] = account.displayName
        app.launchEnvironment["VOI_UI_TEST_LANGUAGE"] = language
        app.launchEnvironment["VOI_UI_TEST_THEME"] = theme
        app.launch()
        dismissBlockingAlertIfPresent()
    }

    private func waitForAtlasHome(timeout: TimeInterval = 25) -> Bool {
        let create = query(A11y.Home.create)
        if create.waitForExistence(timeout: timeout) {
            dismissBlockingAlertIfPresent()
            return true
        }
        return app.tabBars.firstMatch.waitForExistence(timeout: 5)
    }

    /// Taps a Home toolbar item if directly exposed (on iOS 18 & iOS 27 iPhone Duo),
    /// or skips cleanly without leaving a popover open if collapsed on compact iOS 26 toolbars.
    private func tapHomeAction(_ identifier: String, menuLabels: [String]) -> Bool {
        let direct = query(identifier)
        if direct.waitForExistence(timeout: 2.0) && direct.isHittable {
            direct.tap()
            return true
        }
        return false
    }

    private func openSeedSessionSafe() -> Bool {
        _ = selectTab(index: 0, names: ["Buổi tập", "Sessions"])
        let card = query(A11y.Home.card(A11y.Seed.sessionId))
        let byTitle = app.staticTexts[A11y.Seed.sessionTitle]
        // iOS 18 LazyVStack only materializes cards once scrolled near the viewport.
        for _ in 0..<6 {
            if card.waitForExistence(timeout: 2.0) || byTitle.exists {
                break
            }
            app.swipeUp()
            settle(0.3)
        }
        if card.exists {
            reveal(card)
            card.tap()
        } else if byTitle.exists {
            reveal(byTitle)
            byTitle.tap()
        } else {
            return false
        }
        let opened = query(A11y.Session.join).waitForExistence(timeout: 10)
            || query(A11y.Session.more).waitForExistence(timeout: 4)
        settle(0.6)
        return opened
    }

    private func selectTab(index: Int, names: [String]) -> Bool {
        let bar = app.tabBars.firstMatch
        if bar.waitForExistence(timeout: 6) {
            for name in names {
                let btn = bar.buttons[name]
                if btn.exists {
                    btn.tap()
                    return true
                }
            }
            let byIdx = bar.buttons.element(boundBy: index)
            if byIdx.exists {
                byIdx.tap()
                return true
            }
        }
        for name in names {
            let btn = app.buttons[name]
            if btn.exists {
                btn.tap()
                return true
            }
        }
        return false
    }

    private func safeTap(_ identifier: String, timeout: TimeInterval = 8) -> Bool {
        let el = query(identifier)
        guard el.waitForExistence(timeout: timeout) else { return false }
        reveal(el)
        if el.isHittable {
            el.tap()
            return true
        }
        el.coordinate(withNormalizedOffset: CGVector(dx: 0.5, dy: 0.5)).tap()
        return true
    }

    private func tapAnyButton(_ candidates: [String], timeout: TimeInterval = 4) -> Bool {
        for candidate in candidates {
            let byId = query(candidate)
            if byId.waitForExistence(timeout: 1.2) {
                byId.tap()
                return true
            }
            let byLabel = app.buttons[candidate]
            if byLabel.waitForExistence(timeout: 0.8) {
                byLabel.tap()
                return true
            }
        }
        return false
    }

    private func popNavigation() {
        let navBar = app.navigationBars.firstMatch
        if navBar.exists {
            let back = navBar.buttons.element(boundBy: 0)
            if back.exists && back.isHittable {
                back.tap()
                settle(0.3)
                return
            }
        }
        app.swipeRight()
        settle(0.3)
    }

    private func dismissSheetFallback() {
        for label in ["Xong", "Done", "Huỷ", "Hủy", "Cancel", "Đóng", "Close"] {
            let btn = app.navigationBars.buttons[label]
            if btn.exists && btn.isHittable {
                btn.tap()
                settle(0.3)
                return
            }
        }
        app.swipeDown(velocity: .fast)
        settle(0.3)
    }

    private func dismissMenuFallback() {
        app.coordinate(withNormalizedOffset: CGVector(dx: 0.5, dy: 0.9)).tap()
        settle(0.2)
    }

    private func settle(_ seconds: TimeInterval) {
        RunLoop.current.run(until: Date().addingTimeInterval(seconds))
    }

    private func snap(_ name: String) {
        guard app.state == .runningForeground else { return }
        let screenshot = XCUIScreen.main.screenshot()
        let fileURL = outputDir.appendingPathComponent("\(name).png")
        do {
            try screenshot.pngRepresentation.write(to: fileURL)
        } catch {
            // Fall back to test attachment if sandbox prevented direct write.
            let attachment = XCTAttachment(screenshot: screenshot)
            attachment.name = name
            attachment.lifetime = .keepAlways
            add(attachment)
        }
    }
}
