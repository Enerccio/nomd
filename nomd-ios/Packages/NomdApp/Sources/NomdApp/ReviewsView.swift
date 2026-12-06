import NomdClient
import NomdProtocol
import SwiftUI

// MARK: reviews

/// The language model's reviews of a week, a month or a range of days: asking for one, and the ones written.
struct ReviewsView: View {
    @Environment(AppModel.self) private var model
    @State private var reviews: [Review] = []
    @State private var loaded = false
    @State private var period = "week"
    @State private var day = Date()
    @State private var from = Calendar.current.date(byAdding: .day, value: -13, to: Date()) ?? Date()
    @State private var to = Date()
    @State private var question = ""
    @State private var reviewing = false
    @State private var shown: Review?

    var body: some View {
        List {
            Section {
                Picker("Period", selection: $period) {
                    Text("Week").tag("week")
                    Text("Month").tag("month")
                    Text("Days").tag("days")
                }
                .pickerStyle(.segmented)
                if period == "days" {
                    DatePicker("From", selection: $from, displayedComponents: .date)
                    DatePicker("To", selection: $to, in: from..., displayedComponents: .date)
                } else {
                    DatePicker(period == "week" ? "A day of the week" : "A day of the month", selection: $day,
                               displayedComponents: .date)
                    Text(ReviewDays.range(first, last)).foregroundStyle(.secondary)
                }
                TextField("Anything to look at (optional)", text: $question, axis: .vertical)
                Button {
                    Task { await review() }
                } label: {
                    if reviewing {
                        HStack {
                            ProgressView()
                            Text("Reviewing the period…").padding(.leading, 6)
                        }
                    } else {
                        Label("Review", systemImage: "sparkles")
                    }
                }
                .disabled(reviewing || tooLong)
            } header: {
                Text("Review a period")
            } footer: {
                if tooLong {
                    Text("A review covers at most 92 days.")
                } else {
                    Text("The language model reviews the period: the calories and nutrients against your targets, your usual meals, and how it compares with earlier weeks, months and reviews. It can take a few minutes; a review the app stops waiting for still appears here when it is done.")
                }
            }
            Section("Reviews written") {
                if reviews.isEmpty && loaded {
                    Text("No reviews yet.").foregroundStyle(.secondary)
                }
                ForEach(reviews, id: \.id) { review in
                    NavigationLink(value: review) {
                        VStack(alignment: .leading, spacing: 2) {
                            Text(ReviewDays.title(review))
                            if let written = ReviewDays.written(review) {
                                Text(written).font(.caption).foregroundStyle(.secondary)
                            }
                        }
                    }
                    .swipeActions {
                        Button("Delete", role: .destructive) { Task { await remove(review) } }
                    }
                }
            }
        }
        .navigationTitle("Reviews")
        .navigationDestination(for: Review.self) { review in
            ReviewDetailView(review: review) { removed in
                reviews.removeAll { $0.id == removed.id }
            }
        }
        .navigationDestination(item: $shown) { review in
            ReviewDetailView(review: review) { removed in
                reviews.removeAll { $0.id == removed.id }
            }
        }
        .refreshable { await load() }
        .task { await load() }
    }

    private var first: String {
        period == "month" ? ReviewDays.monthStart(Days.local(day)) : ReviewDays.weekStart(Days.local(day))
    }

    private var last: String {
        period == "month" ? ReviewDays.monthEnd(Days.local(day)) : Days.adding(6, to: first)
    }

    private var tooLong: Bool {
        period == "days" && (Calendar.current.dateComponents([.day], from: from, to: to).day ?? 0) >= 92
    }

    private func load() async {
        do {
            reviews = try await model.api.reviews()
            loaded = true
        } catch {
            model.report(error)
        }
    }

    private func review() async {
        reviewing = true
        defer { reviewing = false }
        let asked = question.trimmingCharacters(in: .whitespacesAndNewlines)
        var request = ReviewRequest(period: period, question: asked.isEmpty ? nil : asked)
        if period == "days" {
            request.from = Days.local(from)
            request.to = Days.local(to)
        } else {
            request.day = Days.local(day)
        }
        do {
            let written = try await model.api.review(request)
            question = ""
            await load()
            shown = written
        } catch {
            model.report(error)
        }
    }

    private func remove(_ review: Review) async {
        do {
            try await model.api.removeReview(review.id)
            reviews.removeAll { $0.id == review.id }
        } catch {
            model.report(error)
        }
    }
}

/// A review in full.
struct ReviewDetailView: View {
    @Environment(AppModel.self) private var model
    @Environment(\.dismiss) private var dismiss
    let review: Review
    let removed: (Review) -> Void
    @State private var confirmDelete = false

    var body: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: 12) {
                if let written = ReviewDays.written(review) {
                    Text(review.model.map { "\(written) · \($0)" } ?? written)
                        .font(.caption).foregroundStyle(.secondary)
                }
                if let question = review.question {
                    Text("You asked: \(question)").font(.callout).foregroundStyle(.secondary)
                }
                MarkdownBlocks(text: review.text)
            }
            .frame(maxWidth: .infinity, alignment: .leading)
            .padding()
        }
        .navigationTitle(ReviewDays.title(review))
        .navigationBarTitleDisplayMode(.inline)
        .toolbar {
            ToolbarItem(placement: .primaryAction) {
                Button(role: .destructive) { confirmDelete = true } label: { Image(systemName: "trash") }
                    .accessibilityLabel("Delete")
            }
        }
        .confirmationDialog("Move the review to the trash?", isPresented: $confirmDelete, titleVisibility: .visible) {
            Button("Delete", role: .destructive) {
                Task {
                    do {
                        try await model.api.removeReview(review.id)
                        removed(review)
                        dismiss()
                    } catch {
                        model.report(error)
                    }
                }
            }
        }
    }
}

/// Markdown in blocks: headings, list items and paragraphs, each with its inline Markdown (bold, italics, links).
struct MarkdownBlocks: View {
    let text: String

    var body: some View {
        VStack(alignment: .leading, spacing: 8) {
            ForEach(Array(blocks.enumerated()), id: \.offset) { _, block in
                switch block {
                case .heading(let level, let line):
                    Text(.init(line)).font(level <= 2 ? .title3.bold() : .headline).padding(.top, 4)
                case .item(let mark, let line, let depth):
                    HStack(alignment: .firstTextBaseline, spacing: 6) {
                        Text(mark).monospacedDigit()
                        Text(.init(line))
                    }
                    .padding(.leading, CGFloat(depth) * 16)
                case .paragraph(let line):
                    Text(.init(line))
                }
            }
        }
        .textSelection(.enabled)
    }

    enum Block {
        case heading(Int, String)
        case item(String, String, Int)
        case paragraph(String)
    }

    var blocks: [Block] {
        var result: [Block] = []
        var paragraph: [String] = []
        func flush() {
            if !paragraph.isEmpty {
                result.append(.paragraph(paragraph.joined(separator: " ")))
                paragraph = []
            }
        }
        for raw in text.components(separatedBy: .newlines) {
            let indent = raw.prefix { $0 == " " }.count
            let line = raw.trimmingCharacters(in: .whitespaces)
            if line.isEmpty || line == "---" {
                flush()
                continue
            }
            if line.hasPrefix("#") {
                flush()
                let level = line.prefix { $0 == "#" }.count
                result.append(.heading(level, String(line.dropFirst(level)).trimmingCharacters(in: .whitespaces)))
            } else if line.hasPrefix("- ") || line.hasPrefix("* ") || line.hasPrefix("+ ") {
                flush()
                result.append(.item("•", String(line.dropFirst(2)), indent / 2))
            } else if let dot = line.firstIndex(of: "."), line[..<dot].allSatisfy(\.isNumber), !line[..<dot].isEmpty,
                      line[line.index(after: dot)...].hasPrefix(" ") {
                flush()
                result.append(.item(String(line[...dot]), String(line[line.index(dot, offsetBy: 2)...]), indent / 2))
            } else {
                paragraph.append(line)
            }
        }
        flush()
        return result
    }
}

/// The days of reviews as the app shows them.
enum ReviewDays {
    private static let iso: Calendar = {
        var calendar = Calendar(identifier: .gregorian)
        calendar.timeZone = TimeZone(identifier: "UTC")!
        return calendar
    }()

    /// The Monday of the week of the day.
    static func weekStart(_ day: String) -> String {
        guard let date = Days.date(day) else { return day }
        let weekday = iso.component(.weekday, from: date)
        return Days.adding(-((weekday + 5) % 7), to: day)
    }

    static func monthStart(_ day: String) -> String {
        String(day.prefix(8)) + "01"
    }

    static func monthEnd(_ day: String) -> String {
        guard let date = Days.date(monthStart(day)),
              let next = iso.date(byAdding: .month, value: 1, to: date) else { return day }
        return Days.adding(-1, to: Days.day(next))
    }

    /// "13 Jul 2026 – 19 Jul 2026".
    static func range(_ from: String, _ to: String) -> String {
        "\(date(from)) – \(date(to))"
    }

    private static func date(_ day: String) -> String {
        guard let date = Days.date(day) else { return day }
        var style = Date.FormatStyle(date: .abbreviated, time: .omitted)
        style.timeZone = iso.timeZone
        return date.formatted(style)
    }

    /// "Week: 13 Jul 2026 – 19 Jul 2026".
    static func title(_ review: Review) -> String {
        let kind = switch review.period {
        case "week": String(localized: "Week")
        case "month": String(localized: "Month")
        default: String(localized: "Days")
        }
        return "\(kind): \(range(review.from, review.to))"
    }

    /// When it was written, as the phone writes dates and times.
    static func written(_ review: Review) -> String? {
        guard let created = review.created, let date = try? Date(created, strategy: .iso8601) else { return nil }
        return date.formatted(date: .abbreviated, time: .shortened)
    }
}
