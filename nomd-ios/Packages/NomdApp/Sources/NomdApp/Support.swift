import Foundation
import NomdClient
import NomdProtocol
import SwiftUI

// MARK: numbers

enum Format {
    /// A value as a person reads it: no decimals from 100, one below, two below 1 (and none when it is whole).
    static func number(_ value: Double?, decimals: Int? = nil) -> String {
        guard let value, value.isFinite else { return "–" }
        let digits = decimals ?? (abs(value) >= 100 ? 0 : abs(value) >= 1 ? 1 : 2)
        return value.formatted(.number.precision(.fractionLength(0...digits)))
    }

    static func kcal(_ value: Double?) -> String {
        number(value, decimals: 0) + " kcal"
    }

    static func grams(_ value: Double?) -> String {
        number(value) + " g"
    }

    /// A number typed by the user, with a comma or a point, or a calculation of numbers (`144/30`, `3*60`).
    static func parse(_ text: String) -> Double? {
        Formula.evaluate(text)
    }

    /// The text of a number for a field: empty for none.
    static func field(_ value: Double?) -> String {
        guard let value else { return "" }
        return value.formatted(.number.precision(.fractionLength(0...3)).grouping(.never))
    }
}

// MARK: days

/// Days are ISO strings (`2026-12-04`), as the API has them.
enum Days {
    private static let calendar: Foundation.Calendar = {
        var calendar = Foundation.Calendar(identifier: .gregorian)
        calendar.timeZone = TimeZone(identifier: "UTC")!
        return calendar
    }()

    private static let formatter: DateFormatter = {
        let formatter = DateFormatter()
        formatter.calendar = calendar
        formatter.timeZone = calendar.timeZone
        formatter.locale = Locale(identifier: "en_US_POSIX")
        formatter.dateFormat = "yyyy-MM-dd"
        return formatter
    }()

    static func date(_ day: String) -> Date? {
        formatter.date(from: day)
    }

    static func day(_ date: Date) -> String {
        formatter.string(from: date)
    }

    /// The day of a date the user picked (in the phone's zone).
    static func local(_ date: Date) -> String {
        let parts = Foundation.Calendar.current.dateComponents([.year, .month, .day], from: date)
        return String(format: "%04d-%02d-%02d", parts.year ?? 2000, parts.month ?? 1, parts.day ?? 1)
    }

    /// A date for a date picker of the day (noon in the phone's zone).
    static func picker(_ day: String) -> Date {
        let parts = day.split(separator: "-").compactMap { Int($0) }
        guard parts.count == 3 else { return Date() }
        return Foundation.Calendar.current.date(from: DateComponents(year: parts[0], month: parts[1], day: parts[2], hour: 12)) ?? Date()
    }

    /// The next moment after the date when the phone's clock shows the time of day ("04:00"), nil for a time that is not one.
    static func nextStart(_ time: String, after date: Date) -> Date? {
        let parts = time.split(separator: ":").compactMap { Int($0) }
        guard parts.count == 2 else { return nil }
        return Foundation.Calendar.current.nextDate(after: date, matching: DateComponents(hour: parts[0], minute: parts[1]),
                                                    matchingPolicy: .nextTime)
    }

    static func adding(_ days: Int, to day: String) -> String {
        guard let date = date(day), let moved = calendar.date(byAdding: .day, value: days, to: date) else { return day }
        return self.day(moved)
    }

    /// "Today", "Yesterday", "Tomorrow" or the day as the phone writes dates.
    static func title(_ day: String, today: String?) -> String {
        if let today {
            if day == today { return String(localized: "Today") }
            if day == adding(-1, to: today) { return String(localized: "Yesterday") }
            if day == adding(1, to: today) { return String(localized: "Tomorrow") }
        }
        guard let date = date(day) else { return day }
        var style = Date.FormatStyle(date: .abbreviated, time: .omitted).weekday(.abbreviated)
        style.timeZone = calendar.timeZone
        return date.formatted(style)
    }

    /// The title for a navigation bar, which is narrow: the year only when it is not this one.
    static func barTitle(_ day: String, today: String?) -> String {
        guard let today, day.prefix(4) == today.prefix(4), ![adding(-1, to: today), today, adding(1, to: today)].contains(day),
              let date = date(day) else {
            return title(day, today: today)
        }
        var style = Date.FormatStyle.dateTime.weekday(.abbreviated).day().month(.abbreviated)
        style.timeZone = calendar.timeZone
        return date.formatted(style)
    }

    /// The time now, `08:15`.
    /// Whether the day is after today on this phone: what is logged on it is planned.
    static func isAhead(_ day: String) -> Bool {
        day > local(Date())
    }

    static func timeNow() -> String {
        let parts = Foundation.Calendar.current.dateComponents([.hour, .minute], from: Date())
        return String(format: "%02d:%02d", parts.hour ?? 0, parts.minute ?? 0)
    }

    /// The weekdays as the API names them, Monday first.
    static let weekdays = ["monday", "tuesday", "wednesday", "thursday", "friday", "saturday", "sunday"]

    /// The short name of a weekday of the API in the phone's language ("Mon", "po").
    static func weekdayShort(_ name: String) -> String {
        guard let index = weekdays.firstIndex(of: name) else { return name }
        // the calendar's symbols start on Sunday
        let symbols = Foundation.Calendar.current.shortWeekdaySymbols
        return symbols[(index + 1) % symbols.count]
    }
}

// MARK: foods

extension FoodSummary {
    /// The portion of a key, nil for grams (or units).
    func portion(_ key: String?) -> Portion? {
        guard let key else { return nil }
        return portions.first { $0.key == key }
    }

    /// What the amount is counted in without a portion: grams, or the unit of a supplement.
    var baseUnit: String {
        perUnit ? (unitName ?? String(localized: "unit")) : "g"
    }

    /// The factor of the food's values (per 100 g, or per unit) for an amount of a portion (nil: grams or units).
    func factor(amount: Double, portion key: String?) -> Double? {
        if let portion = portion(key) {
            if perUnit {
                // a supplement's portion is so many units, one when it has no count
                return amount * (portion.units ?? 1)
            }
            guard let grams = portion.grams else { return nil }
            return amount * grams / 100
        }
        return perUnit ? amount : amount / 100
    }

    /// Grams of an amount, nil when unknown (a supplement whose unit's weight is not set).
    func grams(amount: Double, portion key: String?) -> Double? {
        if perUnit {
            let portion = portion(key)
            if let portion, portion.units == nil { return portion.grams.map { $0 * amount } }
            return unitGrams.map { $0 * amount * (portion?.units ?? 1) }
        }
        if let portion = portion(key) { return portion.grams.map { $0 * amount } }
        return amount
    }

    /// "Brand · 52 kcal / 100 g".
    var subtitle: String {
        var parts: [String] = []
        if let brand, !brand.isEmpty { parts.append(brand) }
        if let energy { parts.append(Format.kcal(energy) + (perUnit ? " / " + (unitName ?? String(localized: "unit")) : " / 100 g")) }
        if let source, !own { parts.append(source) }
        return parts.joined(separator: " · ")
    }

    /// The amount to start an entry with: the last one logged, else the default portion, else 100 g (or 1 unit).
    var startAmount: (amount: Double, portion: String?) {
        if let lastAmount, lastAmount > 0 { return (lastAmount, lastPortion) }
        if let defaultPortion, portion(defaultPortion) != nil { return (1, defaultPortion) }
        return (perUnit ? 1 : 100, nil)
    }
}

/// Whose a product's photo is, where it is shown large.
struct PhotoCredit: View {
    var body: some View {
        Text("Photos: Open Food Facts, CC BY-SA").font(.caption2).foregroundStyle(.secondary)
    }
}

extension Food {
    /// The summary of the whole food (for the screens that take one).
    var summary: FoodSummary {
        FoodSummary(id: id, name: name, brand: brand, kind: kind, own: own, perUnit: perUnit, unitName: unitName, unitGrams: unitGrams, source: source,
                    energy: energy, protein: protein, carbs: carbs, fat: fat, portions: portions, defaultPortion: defaultPortion,
                    lastAmount: lastAmount, lastPortion: lastPortion, hasPhoto: hasPhoto, photoSource: photoSource, storage: storage)
    }
}

extension DiaryEntry {
    /// "2 × 1 piece (100 g)", "150 g", "1 tablet".
    var amountText: String {
        let amount = Format.number(self.amount)
        if let unitLabel, portion != nil {
            let grams = self.grams.map { " (" + Format.grams($0) + ")" } ?? ""
            return amount + " × " + unitLabel + grams
        }
        return amount + " " + food.baseUnit
    }
}

// MARK: photos

#if canImport(UIKit)
import UIKit

enum Photos {
    /// A photo to send: turned upright, scaled to `maxSide` at most, JPEG. The server scales again; this keeps the upload small.
    static func prepared(_ image: UIImage, maxSide: CGFloat = 1600) -> Data? {
        let size = image.size
        let scale = min(1, maxSide / max(size.width, size.height, 1))
        let target = CGSize(width: (size.width * scale).rounded(), height: (size.height * scale).rounded())
        let format = UIGraphicsImageRendererFormat()
        format.scale = 1
        let scaled = UIGraphicsImageRenderer(size: target, format: format).image { _ in
            image.draw(in: CGRect(origin: .zero, size: target))
        }
        return scaled.jpegData(compressionQuality: 0.85)
    }

    /// The photo of a receipt or of a part of it: a long one keeps its width, so that its text can be read.
    static func receipt(_ image: UIImage) -> Data? {
        let shorter = max(1, min(image.size.width, image.size.height))
        let longer = max(image.size.width, image.size.height)
        return prepared(image, maxSide: min(17_000, longer * min(1, 1176 / shorter)))
    }

    static func prepared(_ data: Data) -> Data? {
        UIImage(data: data).flatMap { prepared($0) }
    }
}
#endif

// MARK: views

/// A photo of the server's (a food's, a piece's), loaded when shown.
struct ServerPhoto: View {
    @Environment(AppModel.self) private var model
    enum Source: Equatable {
        case food(String)
        /// A food's photo for a list: the thumbnail of a product's.
        case foodSmall(String)
        /// The photo of a product's nutrition table.
        case foodLabel(String)
        /// One of a food's photos: the food's id and the photo's.
        case foodPhoto(String, String)
        case cookware(String)
        /// One of a piece's photos: the piece's id and the photo's.
        case cookwarePhoto(String, String)
        case biometric(String)
        /// A photo of an unknown product in the inventory.
        case stock(String, ProductPhoto)
    }

    let source: Source
    var size: CGFloat = 44
    /// The whole picture in the square (else it fills the square).
    var fit = false
    @State private var data: Data?

    var body: some View {
        Group {
            #if canImport(UIKit)
            if let data, let image = UIImage(data: data) {
                if fit {
                    Image(uiImage: image).resizable().scaledToFit()
                } else {
                    Image(uiImage: image).resizable().scaledToFill()
                }
            } else {
                placeholder
            }
            #else
            placeholder
            #endif
        }
        .frame(width: size, height: size)
        .clipShape(RoundedRectangle(cornerRadius: size / 6))
        .task(id: source) {
            switch source {
            case .food(let id): data = await model.photo(food: id)
            case .foodSmall(let id): data = await model.smallPhoto(food: id)
            case .foodLabel(let id): data = await model.labelPhoto(food: id)
            case .foodPhoto(let id, let photo): data = await model.photo(food: id, photo: photo)
            case .cookware(let id): data = await model.photo(cookware: id)
            case .cookwarePhoto(let id, let photo): data = await model.photo(cookware: id, photo: photo)
            case .stock(let id, let photo): data = await model.photo(stock: id, photo)
            case .biometric(let id): data = await model.photo(biometric: id)
            }
        }
    }

    private var placeholder: some View {
        RoundedRectangle(cornerRadius: size / 6).fill(.quaternary)
            .overlay(Image(systemName: "photo").foregroundStyle(.secondary))
    }
}

/// A small photo from the server; a tap shows it large.
struct ZoomablePhoto: View {
    let source: ServerPhoto.Source
    var size: CGFloat = 44
    @State private var large = false

    var body: some View {
        Button { large = true } label: { ServerPhoto(source: source, size: size) }
            .buttonStyle(.plain)
            .accessibilityLabel(Text("Photo"))
            .sheet(isPresented: $large) {
                NomdNavigation {
                    GeometryReader { space in
                        ServerPhoto(source: source, size: max(44, min(space.size.width, space.size.height) - 32), fit: true)
                            .frame(maxWidth: .infinity, maxHeight: .infinity)
                    }
                    .toolbar {
                        ToolbarItem(placement: .confirmationAction) { Button("Close") { large = false } }
                    }
                }
            }
    }
}

/// A text field of a number (decimal pad), bound to an optional value. It takes a calculation too (`144/30`, `3*60`),
/// with the operators in a row above the keyboard, and shows its result once left; text that is neither is shown red.
struct NumberField: View {
    let title: Text
    @Binding var value: Double?
    var unit: String?
    /// The units the value may be typed in: the unit is a menu of them.
    var units: [InputUnit] = []
    var pickUnit: (InputUnit) -> Void = { _ in }
    @State private var text = ""
    @FocusState private var focused: Bool

    /// A title of the app, translated.
    init(title: LocalizedStringKey, value: Binding<Double?>, unit: String? = nil) {
        self.title = Text(title)
        self._value = value
        self.unit = unit
    }

    /// A title from the server (a nutrient's name), as it is.
    @_disfavoredOverload
    init<S: StringProtocol>(title: S, value: Binding<Double?>, unit: String? = nil, units: [InputUnit] = [],
                            pickUnit: @escaping (InputUnit) -> Void = { _ in }) {
        self.title = Text(title)
        self._value = value
        self.unit = unit
        self.units = units
        self.pickUnit = pickUnit
    }

    /// The keys above the keyboard: the operators and parentheses of a calculation.
    private static let operators: [(symbol: String, name: LocalizedStringKey)] = [
        ("+", "Plus"), ("−", "Minus"), ("×", "Times"), ("÷", "Divided by"), ("(", "Opening parenthesis"),
        (")", "Closing parenthesis"),
    ]

    var body: some View {
        HStack {
            title
            Spacer()
            TextField("–", text: $text)
                .multilineTextAlignment(.trailing)
                .foregroundStyle(!text.isEmpty && value == nil && !focused ? Color.red : Color.primary)
                #if os(iOS)
                .keyboardType(.decimalPad)
                #endif
                .focused($focused)
                .frame(minWidth: 60, maxWidth: 120)
                .fixedSize(horizontal: false, vertical: true)
                .onChange(of: text) { _, new in
                    // the text is the truth while it says the same number: "1," stays as typed
                    let parsed = Format.parse(new)
                    if parsed != value { value = parsed }
                }
            if let unit, units.count > 1 {
                Menu {
                    ForEach(units, id: \.key) { choice in
                        Button(choice.symbol) { pickUnit(choice) }
                    }
                } label: {
                    Text(unit)
                }
                .accessibilityHint(Text("Shows and types the value in another unit"))
            } else if let unit {
                Text(unit).foregroundStyle(.secondary)
            }
        }
        // the whole row focuses the field, not only its few digits
        .contentShape(Rectangle())
        .onTapGesture { focused = true }
        .onAppear { text = Format.field(value) }
        .onChange(of: focused) { _, now in
            // a calculation is replaced by its result once the field is left
            if !now, value != nil, Formula.isCalculation(text) { text = Format.field(value) }
        }
        #if os(iOS)
        .toolbar {
            ToolbarItemGroup(placement: .keyboard) {
                if focused {
                    ForEach(Self.operators, id: \.symbol) { key in
                        Button { text += key.symbol } label: { Text(verbatim: key.symbol).font(.title3) }
                            .accessibilityLabel(key.name)
                    }
                    Spacer()
                }
            }
        }
        #endif
        .onChange(of: value) { _, new in
            if Format.parse(text) != new { text = Format.field(new) }
        }
    }
}

/// The sort of a list of foods: by which value, then which way, named for the value (A to Z, newest first).
struct SortMenu: View {
    @Binding var order: FoodOrder
    let keys: [FoodOrder.Key]

    var body: some View {
        Menu {
            Picker("Sort by", selection: key) {
                ForEach(keys, id: \.self) { key in Text(Self.name(key)).tag(key) }
            }
            if order.key != .match {
                Picker("Order", selection: $order.descending) {
                    Text(Self.direction(order.key, descending: false)).tag(false)
                    Text(Self.direction(order.key, descending: true)).tag(true)
                }
            }
        } label: {
            Image(systemName: "arrow.up.arrow.down")
        }
        .accessibilityLabel("Sort")
    }

    /// The value picked starts the way it is mostly sorted: a bigger number or a newer date first, text from A.
    private var key: Binding<FoodOrder.Key> {
        Binding { order.key } set: { key in
            guard key != order.key else { return }
            order = FoodOrder(key, descending: [.energy, .created, .modified].contains(key))
        }
    }

    private static func name(_ key: FoodOrder.Key) -> LocalizedStringKey {
        switch key {
        case .match: "Best match"
        case .name: "Name"
        case .brand: "Brand"
        case .category: "Category"
        case .energy: "Energy"
        case .created: "Created"
        case .modified: "Last modified"
        }
    }

    private static func direction(_ key: FoodOrder.Key, descending: Bool) -> LocalizedStringKey {
        switch key {
        case .energy: descending ? "Highest first" : "Lowest first"
        case .created, .modified: descending ? "Newest first" : "Oldest first"
        default: descending ? "Z to A" : "A to Z"
        }
    }
}

/// A row of a label and a value.
struct ValueRow: View {
    let title: Text
    let value: String

    /// A title of the app, translated.
    init(title: LocalizedStringKey, value: String) {
        self.title = Text(title)
        self.value = value
    }

    /// A title from the server (a portion's or a nutrient's name), as it is.
    @_disfavoredOverload
    init<S: StringProtocol>(title: S, value: String) {
        self.title = Text(title)
        self.value = value
    }

    var body: some View {
        HStack {
            title
            Spacer()
            Text(value).foregroundStyle(.secondary).monospacedDigit()
        }
    }
}

/// The macronutrients of an amount, small.
struct MacroLine: View {
    let energy: Double?
    let protein: Double?
    let carbs: Double?
    let fat: Double?

    var body: some View {
        HStack(spacing: 10) {
            Text(Format.kcal(energy)).bold()
            Text("P \(Format.number(protein, decimals: 1))")
            Text("C \(Format.number(carbs, decimals: 1))")
            Text("F \(Format.number(fat, decimals: 1))")
        }
        .font(.caption)
        .foregroundStyle(.secondary)
        .monospacedDigit()
    }
}

/// A button that runs an async action, showing a spinner and disabling itself while it runs.
struct AsyncButton<Label: View>: View {
    let action: () async -> Void
    @ViewBuilder let label: () -> Label
    @State private var running = false

    init(action: @escaping () async -> Void, @ViewBuilder label: @escaping () -> Label) {
        self.action = action
        self.label = label
    }

    var body: some View {
        Button {
            running = true
            Task {
                await action()
                running = false
            }
        } label: {
            if running {
                ProgressView()
            } else {
                label()
            }
        }
        .disabled(running)
    }
}

extension AsyncButton where Label == Text {
    init(_ title: LocalizedStringKey, action: @escaping () async -> Void) {
        self.init(action: action) { Text(title) }
    }
}
