import XCTest

/// Photographs the screens of the iPhone app for the printed guide, in the language of `GUIDE_LANG`. The app is driven by its texts,
/// which come from its String Catalog, so one script takes both languages. Each picture starts from a freshly opened app.
/// Environment (bin/ios-shots.sh): GUIDE_LANG, GUIDE_CATALOG (Localizable.xcstrings), GUIDE_OUT (folder), GUIDE_ONLY (names, comma separated),
/// GUIDE_SERVER, GUIDE_TZ.
@MainActor
final class GuideShots: XCTestCase {
    private let env = ProcessInfo.processInfo.environment
    private let app = XCUIApplication(bundleIdentifier: "io.github.enerccio.nomd")
    private var strings: [String: Any] = [:]
    private lazy var screen = app.frame
    private var lang: String { env["GUIDE_LANG"] ?? "en" }

    override func setUp() async throws {
        continueAfterFailure = true
        let data = try Data(contentsOf: URL(fileURLWithPath: env["GUIDE_CATALOG"]!))
        strings = (try JSONSerialization.jsonObject(with: data) as! [String: Any])["strings"] as! [String: Any]
        if let zone = env["GUIDE_TZ"], !zone.isEmpty { app.launchEnvironment["TZ"] = zone }
    }

    /// The app's text in the language of the pictures.
    private func L(_ key: String) -> String {
        guard lang != "en", let entry = strings[key] as? [String: Any], let all = entry["localizations"] as? [String: Any],
              let one = all[lang] as? [String: Any], let unit = one["stringUnit"] as? [String: Any], let value = unit["value"] as? String else { return key }
        return value
    }

    /// A text of the made-up data (lib/tr.mjs).
    private func say(_ en: String, _ sk: String) -> String { lang == "sk" ? sk : en }

    // MARK: finding and touching

    /// Something seen on the screen: its frame, and a touch in its middle.
    private struct Spot {
        let app: XCUIApplication
        let frame: CGRect
        @MainActor func point(_ dx: Double = 0.5, _ dy: Double = 0.5) -> XCUICoordinate {
            app.coordinate(withNormalizedOffset: .zero).withOffset(CGVector(dx: frame.minX + frame.width * dx, dy: frame.minY + frame.height * dy))
        }
        @MainActor func tap() { point().tap() }
    }

    /// The first thing with the label on the free part of the screen, buttons first. It reads the screen once (a query for each kind of
    /// element, with a test whether it can be touched, takes half a minute).
    private func seen(_ label: String, starting: Bool = false, button: Bool = false, first: Bool = false) -> Spot? {
        guard let root = try? app.snapshot() else { return nil }
        let height = root.frame.height, width = root.frame.width
        var found: [(Int, CGRect)] = []
        func walk(_ node: XCUIElementSnapshot) {
            let text = node.label
            if text == label || starting && text.hasPrefix(label) {
                let frame = node.frame, kind = node.elementType
                if frame.width > 1, frame.height > 1, frame.midY > 60, frame.midY < height - 20, frame.midX > 0, frame.midX < width {
                    if kind == .button || kind == .switch { found.append((0, frame)) } else if !button, kind != .image { found.append((1, frame)) }
                }
            }
            node.children.forEach(walk)
        }
        walk(root)
        // of two buttons with the label the later one is in the sheet on top
        return ((first ? found.first { $0.0 == 0 } : found.last { $0.0 == 0 }) ?? found.first).map { Spot(app: app, frame: $0.1) }
    }

    private func pause(_ seconds: Double) { RunLoop.current.run(until: Date().addingTimeInterval(seconds)) }

    private func find(_ label: String, starting: Bool = false, button: Bool = false, scrolls: Int = 0, wait: Double = 6) throws -> Spot {
        let end = Date().addingTimeInterval(wait)
        repeat {
            if let element = seen(label, starting: starting, button: button) { return element }
            if scrolls > 0 { break }
            pause(0.3)
        } while Date() < end
        for _ in 0..<scrolls {
            drag(0.4)
            if let element = seen(label, starting: starting, button: button), element.frame.midY < screen.height * 0.86 { return element }
        }
        throw NSError(domain: "not found: \(label)", code: 1)
    }

    private func tap(_ label: String, starting: Bool = false, button: Bool = false, scrolls: Int = 0) throws {
        var spot = try find(label, starting: starting, button: button, scrolls: scrolls)
        if spot.frame.midY > screen.height * 0.86, app.tabBars.firstMatch.isHittable {   // under the tab bar
            drag(0.25)
            spot = try find(label, starting: starting, button: button, wait: 1)
        }
        spot.tap()
        pause(0.8)
    }

    /// Drags the content up by a part of the screen, without a throw at the end.
    private func drag(_ part: Double, x: Double = 0.03) {
        let from = app.coordinate(withNormalizedOffset: CGVector(dx: x, dy: part > 0 ? 0.8 : 0.3))
        from.press(forDuration: 0.05, thenDragTo: app.coordinate(withNormalizedOffset: CGVector(dx: x, dy: (part > 0 ? 0.8 : 0.3) - part)),
                   withVelocity: 450, thenHoldForDuration: 0.35)
    }

    /// Scrolls until the label is near `y` (a part of the screen's height). Where the list ends first, it stays there.
    private func top(_ label: String, starting: Bool = false, at y: Double = 0.17) throws {
        var element = try find(label, starting: starting, scrolls: 14)
        for _ in 0..<7 {
            let off = element.frame.midY / screen.height - y
            if abs(off) < 0.03 { break }
            drag(max(-0.4, min(0.5, off * 0.8)))
            if let again = seen(label, starting: starting) {
                if abs(again.frame.midY - element.frame.midY) < 4 { break }
                element = again
            } else {
                drag(-0.2)   // too far: it is above the screen
                element = try find(label, starting: starting, wait: 1)
            }
        }
        pause(0.4)
    }

    private func type(_ label: String, _ text: String) throws {
        let field = app.descendants(matching: .any).matching(NSPredicate(format: "(elementType == 49 OR elementType == 50 OR elementType == 52 OR elementType == 45) AND (placeholderValue == %@ OR label == %@)", label, label)).firstMatch
        guard field.waitForExistence(timeout: 6) else { throw NSError(domain: "no field: \(label)", code: 1) }
        field.tap()
        pause(0.5)
        app.typeText(text)
    }

    /// Writes into the message field of a chat and sends it.
    private func chat(_ text: String) throws {
        let field = app.textViews.firstMatch.exists ? app.textViews.firstMatch : app.textFields.firstMatch
        field.tap()
        pause(0.5)
        app.typeText(text)
        pause(0.5)
        // not by `tap`: the keyboard's return key has the same label in Slovak
        app.buttons.matching(NSPredicate(format: "label == %@", L("Send"))).firstMatch.tap()
        pause(0.8)
    }

    private func waitFor(_ part: String, _ seconds: Double = 25) {
        _ = app.descendants(matching: .any).matching(NSPredicate(format: "label CONTAINS %@", part)).firstMatch.waitForExistence(timeout: seconds)
        pause(1.2)
    }

    private func tab(_ key: String) throws {
        app.tabBars.buttons.matching(NSPredicate(format: "label == %@", L(key))).firstMatch.tap()
        pause(1.5)
    }

    private func open(_ tabKey: String? = nil) throws {
        app.terminate()
        app.launch()
        _ = app.tabBars.firstMatch.waitForExistence(timeout: 15)
        pause(1.5)
        if let tabKey { try tab(tabKey) }
    }

    /// The buttons at the right end of the navigation bar, the last one first.
    private func barButton(_ fromRight: Int = 0) -> XCUIElement {
        let buttons = app.navigationBars.firstMatch.buttons.allElementsBoundByIndex.filter { $0.isHittable }.sorted { $0.frame.midX > $1.frame.midX }
        return buttons[fromRight]
    }

    private func snap(_ name: String) {
        pause(0.5)
        let folder = URL(fileURLWithPath: env["GUIDE_OUT"]!)
        try? XCUIScreen.main.screenshot().pngRepresentation.write(to: folder.appendingPathComponent(name + ".png"))
        print("SHOT \(name)")
    }

    private func shot(_ name: String, _ steps: () throws -> Void) {
        if let only = env["GUIDE_ONLY"], !only.isEmpty, !only.split(separator: ",").contains(where: { $0 == name }) { return }
        do {
            try steps()
            snap(name)
        } catch {
            print("SHOTFAIL \(name): \((error as NSError).domain)")
            snap("_fail-" + name)
        }
    }

    // MARK: the pictures

    func test1Login() throws {
        app.launch()
        if app.tabBars.firstMatch.waitForExistence(timeout: 4) { return }
        let server = app.textFields.element(boundBy: 0), login = app.textFields.element(boundBy: 1)
        server.tap(); app.typeText("192.168.1.20:8080")
        login.tap(); app.typeText("alex")
        drag(-0.02)
        app.swipeDown()
        shot("login") { }
        server.tap()
        app.typeText(String(repeating: XCUIKeyboardKey.delete.rawValue, count: 24) + env["GUIDE_SERVER"]!)
        app.secureTextFields.firstMatch.tap()
        app.typeText("nomd-demo\n")
        XCTAssertTrue(app.tabBars.firstMatch.waitForExistence(timeout: 20))
        pause(3)
    }

    func test2Diary() throws {
        shot("diary") { try open() }
        shot("diary-meals") { try open(); try top(say("Breakfast", "Raňajky")) }
        shot("diary-lower") { try open(); try top(L("Supplements")) }
        shot("diary-notes") { try open(); try top(L("Notes")) }
        shot("diary-calendar") { try open(); try tap(L("Today"), starting: true) }
        shot("diary-plus") { try open(); barButton().tap(); pause(1) }
        shot("diary-add") { try open(); try tap(L("Add food"), scrolls: 4) }
        shot("diary-add-search") {
            try open(); try tap(L("Add food"), scrolls: 4)
            app.searchFields.firstMatch.tap(); pause(0.4)
            app.typeText(say("rice cooked", "ryža varená") + "\n"); pause(3)
        }
        shot("diary-amount") {
            try open(); try tap(L("Add food"), scrolls: 4)
            app.searchFields.firstMatch.tap(); pause(0.4)
            app.typeText(say("greek yogurt", "grécky jogurt") + "\n"); pause(3)
            try tap(say("Greek yogurt 2 %", "Grécky jogurt 2 %"), starting: true)
        }
        shot("diary-entry") { try open(); try tap(say("Whole milk", "Plnotučné mlieko"), starting: true, scrolls: 5) }
        shot("diary-swipe-left") {
            try open(); try top(say("Breakfast", "Raňajky"), at: 0.3)
            let row = try find(say("Whole milk", "Plnotučné mlieko"), starting: true)
            row.point(0.8).press(forDuration: 0.05, thenDragTo: app.coordinate(withNormalizedOffset: CGVector(dx: 0.45, dy: row.frame.midY / screen.height)))
        }
        shot("diary-swipe-right") {
            try open(); try top(say("Snacks", "Občerstvenie"), at: 0.35)
            let row = try find(say("Greek yogurt 2 %", "Grécky jogurt 2 %"), starting: true)
            row.point(0.1).press(forDuration: 0.05, thenDragTo: app.coordinate(withNormalizedOffset: CGVector(dx: 0.7, dy: row.frame.midY / screen.height)))
        }
        shot("diary-meal-menu") {
            try open(); try top(say("Lunch", "Obed"), at: 0.3)
            try tap(L("The meal"), button: true)
        }
        shot("diary-exercise") {
            try open(); try tap(L("Add exercise"), scrolls: 8)
            try type(L("Search activities (running, cycling…)"), say("running", "beh")); app.typeText("\n"); pause(2.5)
        }
        shot("diary-measurement") { try open(); try tap(L("Add a measurement"), scrolls: 8) }
        shot("diary-words") {
            try open(); barButton().tap(); pause(0.8); try tap(L("Log by words or photos"))
            try chat(say("2 eggs, a slice of bread with butter and a coffee", "2 vajcia, krajec chleba s maslom a káva"))
            waitFor(say("I found all", "Všetko som")); app.swipeUp(); pause(1)
        }
        shot("diary-ask") {
            try open(); try tap(L("Ask about the diary"), scrolls: 12)
            try chat(say("What gives me the most protein today?", "Z čoho mám dnes najviac bielkovín?"))
            waitFor(say("You have", "Dnes máte"))
        }
        shot("diary-evaluation") { try open(); try tap(L("The day before"), button: true); pause(1.5); try top(L("Notes")) }
        shot("diary-holiday") {
            try open(); try tap(L("Holiday"), scrolls: 14); pause(1.5)
            for _ in 0..<8 { drag(-0.5) }
        }
        if env["GUIDE_ONLY"]?.isEmpty != false || env["GUIDE_ONLY"]!.contains("diary-holiday") {
            try? open(); try? tap(L("Take back the holiday"), scrolls: 14); pause(1)
        }
        shot("diary-search") {
            try open(); try tap(L("Search the diary"), button: true)
            app.textFields.firstMatch.tap(); app.typeText(say("chili", "chilli") + "\n"); pause(0.5)
            try tap(L("Search"), button: true, scrolls: 0); pause(2)
        }
    }

    func test3Foods() throws {
        shot("foods") { try open("Foods") }
        shot("foods-plus") { try open("Foods"); barButton().tap(); pause(1) }
        shot("foods-page") { try open("Foods"); try tap(say("Oat flakes", "Ovsené vločky"), starting: true, scrolls: 10) }
        shot("foods-new") { try open("Foods"); barButton().tap(); pause(0.8); try tap(L("New food")) }
        shot("foods-all") {
            try open("Foods"); try tap(L("All foods"), button: true)
            app.searchFields.firstMatch.tap(); app.typeText(say("spinach raw", "špenát surový") + "\n"); pause(3)
        }
        shot("recipes") { try open("Foods"); try tap(L("Recipes"), button: true) }
        shot("recipe-page") {
            try open("Foods"); try tap(L("Recipes"), button: true); try tap(say("Vegetable chili", "Zeleninové chilli"), starting: true); pause(1)
        }
        shot("recipe-storage") {
            try open("Foods"); try tap(L("Recipes"), button: true); try tap(say("Vegetable chili", "Zeleninové chilli"), starting: true); pause(1)
            try top(L("Storage"))
        }
        shot("recipe-edit") {
            try open("Foods"); try tap(L("Recipes"), button: true); try tap(say("Banana pancakes", "Banánové lievance"), starting: true); pause(1)
            try tap(L("Change the ingredients"), scrolls: 8); pause(1)
        }
        shot("recipe-home") {
            try open("Foods"); try tap(L("Recipes"), button: true); try tap(say("Chicken and rice", "Kura s ryžou"), starting: true); pause(1)
            try top(L("At home"))
        }
        shot("recipe-cooked") {
            try open("Foods"); try tap(L("Recipes"), button: true); try tap(say("Chicken and rice", "Kura s ryžou"), starting: true); pause(1)
            try top(L("At home")); seen(L("Cooked"), button: true, first: true)?.tap(); pause(6)
        }
        shot("supplements") { try open("Foods"); try tap(L("Supplements"), button: true) }
        shot("recipe-assistant") {   // the last one: it leaves an unsaved recipe behind
            try open("Foods"); try tap(L("Recipes"), button: true); try tap(say("Banana pancakes", "Banánové lievance"), starting: true); pause(1)
            try tap(L("Change the ingredients"), scrolls: 8); pause(1); try tap(L("Assistant"), button: true)
            try chat(say("Make it 120 g of oat flakes and 2 bananas, final weight 350 g, 4 portions", "Daj 120 g vločiek a 2 banány, výsledná hmotnosť 350 g, 4 porcie"))
            waitFor(say("Done:", "Hotovo:"))
        }
    }

    func test4Inventory() throws {
        shot("inventory") { try open("Inventory") }
        shot("inventory-list") { try open("Inventory"); drag(0.5) }
        shot("inventory-item") { try open("Inventory"); try tap(say("Oat flakes", "Ovsené vločky"), starting: true, scrolls: 6) }
        shot("inventory-put") { try open("Inventory"); try tap(L("To put away"), starting: true) }
        shot("inventory-shopping") { try open("Inventory"); try tap(L("Shopping") + ",", starting: true); pause(1) }
        shot("inventory-list-shop") { try open("Inventory"); try tap(L("Shopping list"), starting: true); pause(1) }
        shot("inventory-receipts") { try open("Inventory"); try tap(L("Receipts"), starting: true); pause(1) }
        shot("inventory-receipt") {
            try open("Inventory"); try tap(L("Receipts"), starting: true); pause(1)
            try tap(say("Greenfield Market", "Potraviny Zelené pole"), starting: true); pause(1)
        }
        shot("inventory-eat") {
            try open("Inventory"); try tap(L("What should I eat?"), starting: true)
            try? tap(L("Suggest"), button: true); waitFor(say("Yogurt bowl", "Jogurt s"))
        }
        shot("inventory-cook") {
            try open("Inventory"); try tap(L("What can I cook?"), starting: true); pause(1)
            try? tap(L("Let the model pick"), button: true); waitFor(say("The banana pancakes", "Banánové lievance dnes"), 12)
        }
        shot("inventory-planner") { try open("Inventory"); try tap(L("Cooking planner"), starting: true); pause(2) }
    }

    func test5Statistics() throws {
        shot("statistics") { try open("Statistics"); pause(1) }
        shot("statistics-trend") { try open("Statistics"); pause(1); try top(L("Weight trend")) ; pause(1) }
        shot("statistics-gaps") { try open("Statistics"); try tap(L("Nutrient gaps"), starting: true); pause(1.5) }
        shot("statistics-reviews") { try open("Statistics"); try tap(L("Reviews"), starting: true); pause(1) }
        shot("statistics-review") {
            try open("Statistics"); try tap(L("Reviews"), starting: true); pause(1)
            pause(2)
            try tap(L("Week") + ":", starting: true); pause(4)
        }
    }

    func test6More() throws {
        shot("more") { try open("More") }
        shot("more-stacks") { try open("More"); try tap(L("Supplements")); pause(1) }
        shot("more-stack") { try open("More"); try tap(L("Supplements")); pause(1); try tap(say("Morning", "Ráno"), starting: true); pause(1) }
        shot("more-kitchenware") { try open("More"); try tap(L("Kitchenware")); pause(3) }
        shot("more-piece") { try open("More"); try tap(L("Kitchenware")); pause(1); try tap(say("Blue pot", "Modrý hrniec"), starting: true); pause(1) }
        shot("more-weighing") {
            try open("More"); try tap(L("Weighing calculator")); pause(1)
            try tap(L("Pot"), starting: true); pause(1); try tap(say("Blue pot", "Modrý hrniec"), starting: true); pause(1.5)
            app.textFields.firstMatch.tap(); app.typeText("1890"); pause(0.8)
        }
        shot("more-stored") { try open("More"); try tap(L("Stored food")); pause(1) }
        shot("more-bloodwork") { try open("More"); try tap(L("Bloodwork")); pause(1) }
        shot("more-marker") {
            try open("More"); try tap(L("Bloodwork")); pause(1)
            try tap(say("Vitamin D", "Vitamín D"), starting: true, scrolls: 5); pause(1.5)
        }
        shot("more-sharing") { try open("More"); try tap(L("Sharing"), starting: true); pause(1) }
        shot("more-offer") { try open("More"); try tap(L("Sharing"), starting: true); pause(1); try tap(say("Nut bread", "Orechový chlieb"), starting: true); pause(1.5) }
        shot("more-share") {
            try open("Foods"); try tap(say("Greek yogurt 2 %", "Grécky jogurt 2 %"), starting: true, scrolls: 6); pause(1)
            try tap(L("Share…"), scrolls: 12); pause(1)
        }
        shot("more-body") { try open("More"); try tap(L("Body and daily energy")); pause(1) }
        shot("more-body-limit") { try open("More"); try tap(L("Body and daily energy")); pause(1); try top(L("Computed")) }
        shot("more-targets") { try open("More"); try tap(L("Nutrient targets")); pause(1) }
        shot("more-health") { try open("More"); try tap(L("Apple Health")); pause(1) }
    }
}
