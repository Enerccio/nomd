import NomdClient
import NomdProtocol
import SwiftUI

/// A day of the diary: the budget, the foods by meal group, supplements, exercise and measurements, and what to do with them.
struct DiaryView: View {
    @Environment(AppModel.self) private var model
    @State private var day: String?
    @State private var diary: DiaryDay?
    @State private var loading = false
    @State private var sheet: Sheet?
    /// The evaluator is at work.
    @State private var evaluating = false
    /// The day to evaluate once the opinion's sheet is gone: an error shown while it closes would be lost.
    @State private var evaluateNext: String?
    /// Repaying the debt of a cheat meal before the day early: the kcal typed.
    @State private var repaying = false
    @State private var repayText = ""
    /// Moving what the finished day left of its budget to the next day: the kcal typed.
    @State private var saving = false
    @State private var saveText = ""
    @State private var picking = false
    @State private var width: CGFloat = 0
    @State private var pickedDate = Date()
    /// Entries being moved to another meal (an entry, or a group of foods whole) and the meal they are in.
    @State private var moving: (ids: [String], from: String)?
    /// Entries being dragged (an entry, or a group of foods whole), while the drag lasts.
    @State private var dragging: [String]?
    /// Where the meals' rows are on the screen, for the places to drop a dragged food between them.
    @State private var rowFrames = RowFrames()
    /// The entries a drag last asked for: they become `dragging` when the drag starts.
    @State private var dragSource = DragSource()
    @Environment(\.scenePhase) private var scenePhase

    enum Sheet: Identifiable {
        case add(group: String?)
        case edit(DiaryEntry)
        case assistant(group: String?)
        case exercise(Exercise?)
        case biometric(Biometric?)
        case note
        /// What the user tells the evaluator about the day.
        case opinion
        case chat
        case eat
        case search
        case copy(entries: [String], group: String)
        case share(entries: [String], name: String)
        /// A group of foods of a meal: a new one starting with the entries chosen, or the group of the key.
        case bundle(group: String, key: String?, chosen: [String], name: String)

        var id: String {
            switch self {
            case .add(let group): "add-\(group ?? "")"
            case .edit(let entry): "edit-" + entry.id
            case .assistant(let group): "assistant-\(group ?? "")"
            case .exercise(let exercise): "exercise-" + (exercise?.id ?? "")
            case .biometric(let biometric): "biometric-" + (biometric?.id ?? "")
            case .note: "note"
            case .opinion: "opinion"
            case .chat: "chat"
            case .eat: "eat"
            case .search: "search"
            case .copy(let entries, _): "copy-" + entries.joined(separator: ",")
            case .share(let entries, _): "share-" + entries.joined(separator: ",")
            case .bundle(_, let key, let chosen, _): "bundle-" + (key ?? chosen.joined(separator: ","))
            }
        }
    }

    var body: some View {
        NomdNavigation {
            List {
                if let diary {
                    content(diary)
                } else if loading {
                    ProgressView().frame(maxWidth: .infinity)
                }
            }
            .listStyle(.insetGrouped)
            .refreshable { await load() }
            // while a food is dragged, places to drop it between the rows: over the list, since a list takes no drop
            // inside it on iOS 27
            .overlay {
                if dragging != nil, let diary, !diary.completed {
                    DropSlots(frames: rowFrames) { items, row, before in
                        dropAt(items, row: row, before: before)
                    }
                }
            }
            .modifier(DragPhases(started: { dragging = dragSource.value }, ended: { dragging = nil }))
            .navigationTitle(diary.map { Days.title($0.day, today: $0.today) } ?? String(localized: "Diary"))
            .navigationBarTitleDisplayMode(.inline)
            .toolbar { toolbar }
            .background {
                GeometryReader { geometry in
                    Color.clear.onAppear { width = geometry.size.width }
                        .onChange(of: geometry.size.width) { _, new in width = new }
                }
            }
            .task(id: "\(day ?? "")-\(model.diaryVersion)") { await load() }
            // at the day start of the user's settings a diary on today moves on to the new day
            .task(id: "\(diary?.today ?? "")-\(diary?.dayStart ?? "")") { await waitForDayTurn() }
            .onChange(of: scenePhase) { _, phase in
                if phase == .active { Task { await followToday() } }
            }
            .sheet(item: $sheet, onDismiss: {
                let next = evaluateNext
                evaluateNext = nil
                Task {
                    await load()
                    if let next { await evaluate(next) }
                }
            }) { sheet in
                sheetView(sheet)
            }
            .confirmationDialog("Move to another meal",
                                isPresented: Binding(get: { moving != nil }, set: { if !$0 { moving = nil } }),
                                titleVisibility: .visible) {
                if let moving, let diary {
                    ForEach(groups(diary).filter { $0.key != moving.from }, id: \.key) { target in
                        Button(target.name) { Task { await move(moving.ids, to: target.key) } }
                    }
                }
            }
            .sheet(isPresented: $picking) {
                NomdNavigation {
                    VStack {
                        DatePicker("Day", selection: $pickedDate, displayedComponents: .date)
                            .datePickerStyle(.graphical)
                        if let diary, diary.day != diary.today {
                            Button("Today") {
                                day = diary.today
                                picking = false
                            }
                            .buttonStyle(.bordered)
                        }
                    }
                    .padding(.horizontal)
                    .frame(maxHeight: .infinity, alignment: .top)
                    .toolbar {
                        ToolbarItem(placement: .confirmationAction) {
                            Button("Open") {
                                day = Days.local(pickedDate)
                                picking = false
                            }
                        }
                        ToolbarItem(placement: .cancellationAction) { Button("Cancel") { picking = false } }
                    }
                }
                // half of a small screen is too low for a month
                .presentationDetents([.height(520), .large])
            }
            .gesture(DragGesture(minimumDistance: 40).onEnded { drag in
                guard abs(drag.translation.width) > abs(drag.translation.height) * 2 else { return }
                move(drag.translation.width < 0 ? 1 : -1)
            })
        }
    }

    // MARK: content

    @ViewBuilder
    private func content(_ diary: DiaryDay) -> some View {
        if model.offline || !model.pending.isEmpty {
            Section { OfflineBanner(reload: { await load() }) }
        }
        Section {
            BudgetView(diary: diary)
        }
        Section {
            WaterView(diary: diary,
                      add: { ml in Task { await changeWater(DayChange(waterAdd: ml)) } },
                      set: { ml in Task { await changeWater(DayChange(water: ml)) } })
        }
        if let cooking = diary.cooking, !cooking.isEmpty {
            Section("To cook") { ForEach(cooking) { PlanRow(plan: $0, named: true) { await load() } } }
        }
        let allGroups = groups(diary)
        ForEach(allGroups, id: \.key) { group in
            let entries = groupEntries(diary, group.key)
            let units = EntryUnit.units(entries)
            let rows = MealRow.rows(units) + (diary.completed ? [] : [.add])
            Section {
                ForEach(rows) { row in
                    Group {
                        switch row {
                        case .add:
                            Button {
                                sheet = .add(group: group.key.isEmpty ? nil : group.key)
                            } label: {
                                Label("Add food", systemImage: "plus")
                            }
                        case .single(let entry):
                            entryRow(entry, group: group.key, inBundle: false, diary: diary)
                        case .member(let entry):
                            entryRow(entry, group: group.key, inBundle: true, diary: diary)
                                .padding(.leading, 20)
                        case .bundle(let key, let name, let members):
                            bundleRow(key: key, name: name, members: members, group: group.key, diary: diary)
                        }
                    }
                    .modifier(RowFrame(row: RowKey(group: group.key, row: row.id), frames: rowFrames))
                }
                .dropDestination(for: String.self) { items, offset in
                    // between a group's row and its last food: into the group
                    if let into = MealRow.into(rows, offset) {
                        Task { await join(EntryDrag.ids(items), into: group.key, units: units, bundle: into.bundle, at: into.index) }
                    } else {
                        Task { await arrange(EntryDrag.ids(items), into: group.key, units: units,
                                             at: MealRow.unitOffset(rows, offset)) }
                    }
                }
            } header: {
                GroupHeader(name: group.name, entries: entries, skipped: skip(diary, group.key)) {
                    if !entries.isEmpty {
                        groupMenu(entries, group: group.key, groups: allGroups)
                    } else if canSkip(diary, group.key) {
                        skipMenu(diary, group: group.key)
                    }
                }
                .modifier(RowFrame(row: RowKey(group: group.key, row: RowKey.header), frames: rowFrames))
            }
        }
        if !diary.stacks.isEmpty || diary.entries.contains(where: { $0.fromStack == true }) {
            let entries = diary.entries.filter { $0.fromStack == true }
            Section {
                ForEach(diary.stacks, id: \.stack) { stack in
                    Toggle(isOn: Binding(get: { stack.taken }, set: { taken in Task { await take(stack, taken) } })) {
                        VStack(alignment: .leading) {
                            Text(stack.name)
                            if let time = stack.time {
                                Text(time + (stack.autoLog ? " · " + String(localized: "logs itself") : "")).font(.caption).foregroundStyle(.secondary)
                            }
                        }
                    }
                    .disabled(diary.completed)
                }
                ForEach(entries, id: \.id) { entry in
                    Button { sheet = .edit(entry) } label: { EntryRow(entry: entry, waiting: model.waiting(entry)) }
                        .buttonStyle(.plain)
                        .swipeActions {
                            Button("Delete", role: .destructive) { Task { await remove(entry) } }
                        }
                }
            } header: {
                GroupHeader(name: String(localized: "Supplements"), entries: entries)
            }
        }
        Section {
            ForEach(diary.exercises, id: \.id) { exercise in
                Button { sheet = .exercise(exercise) } label: {
                    HStack {
                        VStack(alignment: .leading) {
                            Text(exercise.name ?? String(localized: "Exercise"))
                            Text([exercise.minutes.map { Format.number($0, decimals: 0) + " min" }, exercise.time]
                                .compactMap { $0 }.joined(separator: " · "))
                                .font(.caption).foregroundStyle(.secondary)
                        }
                        Spacer()
                        Text("−" + Format.kcal(exercise.energy)).monospacedDigit().foregroundStyle(.secondary)
                    }
                }
                .buttonStyle(.plain)
                .swipeActions {
                    Button("Delete", role: .destructive) {
                        Task { await change { try await model.api.removeExercise(exercise.id) } }
                    }
                }
            }
            Button { sheet = .exercise(nil) } label: { Label("Add exercise", systemImage: "figure.run") }
        } header: {
            Text("Exercise")
        }
        Section {
            ForEach(diary.biometrics, id: \.id) { biometric in
                Button { sheet = .biometric(biometric) } label: {
                    HStack {
                        Text(model.metric(biometric.metric)?.name ?? biometric.metric)
                        Spacer()
                        if biometric.hasPhoto {
                            BodyPhotoThumbnail(biometric: biometric)
                        } else {
                            Text(Format.number(biometric.value) + " " + (biometric.unit ?? ""))
                                .monospacedDigit().foregroundStyle(.secondary)
                        }
                    }
                }
                .buttonStyle(.plain)
                .swipeActions {
                    Button("Delete", role: .destructive) {
                        Task { await change { try await model.api.removeBiometric(biometric.id) } }
                    }
                }
            }
            Button { sheet = .biometric(nil) } label: { Label("Add a measurement", systemImage: "heart.text.square") }
        } header: {
            Text("Measurements")
        }
        Section {
            if let note = diary.note, !note.isEmpty {
                Text(note)
            }
            Button { sheet = .note } label: {
                Label(diary.note?.isEmpty == false ? "Change the note" : "Write a note", systemImage: "note.text")
            }
            if let aiNote = diary.aiNote, !aiNote.isEmpty {
                MarkdownBlocks(text: aiNote).font(.callout)
            }
            if let opinion = diary.opinion, !opinion.isEmpty {
                Text("Your opinion: \(opinion)").font(.callout).italic()
            }
            Button { sheet = .opinion } label: {
                Label(diary.opinion?.isEmpty == false ? "Change my opinion" : "My opinion for the evaluator",
                      systemImage: "text.bubble")
            }
            Button { Task { await evaluate(diary.day) } } label: {
                if evaluating {
                    ProgressView()
                } else {
                    Label(diary.aiNote?.isEmpty == false ? "Evaluate again" : "Evaluate the day", systemImage: "sparkles")
                }
            }
            .disabled(evaluating)
            Button { sheet = .chat } label: { Label("Ask about the diary", systemImage: "bubble.left.and.bubble.right") }
            Button { sheet = .eat } label: { Label("What should I eat?", systemImage: "fork.knife.circle") }
        } header: {
            Text("Notes")
        }
        Section {
            if !diary.completed, let holiday = diary.holiday {
                // it raises the limit to what the user burns: off when it would not
                AsyncButton {
                    await change { _ = try await model.api.changeDay(diary.day, DayChange(holiday: !holiday.on)) }
                } label: {
                    Label(holiday.on ? "Take back the holiday" : "Holiday", systemImage: "beach.umbrella")
                }
                .disabled(!holiday.on && (holiday.raise ?? 0) < 0.5)
            }
            if !diary.completed, let cheat = diary.cheat {
                // one cheat meal within 7 days: another near this day keeps it from having one
                AsyncButton {
                    await change { _ = try await model.api.changeDay(diary.day, DayChange(cheat: !cheat.on)) }
                } label: {
                    Label(cheat.on ? "Take back the cheat meal" : "Cheat meal", systemImage: "gift")
                }
                .disabled(!cheat.on && cheat.blockedBy != nil)
            }
            if !diary.completed, let cheat = diary.cheat, let cheatDay = cheat.day, cheatDay != diary.day,
               (cheat.remaining ?? 0) > 0 || (cheat.repay ?? 0) > 0 {
                Button {
                    // what was repaid so far, else all of the debt left after the day's share
                    let repay = cheat.repay ?? 0
                    repayText = Format.number(repay > 0 ? repay : (cheat.remaining ?? 0) + repay, decimals: 0)
                    repaying = true
                } label: {
                    Label("Repay early", systemImage: "dollarsign.arrow.circlepath")
                }
                .alert("Repay early", isPresented: $repaying) {
                    TextField("kcal", text: $repayText).keyboardType(.numberPad)
                    Button("Save") {
                        if let kcal = Format.parse(repayText), kcal >= 0 {
                            Task { await change { _ = try await model.api.changeDay(diary.day, DayChange(cheatRepay: kcal)) } }
                        }
                    }
                    Button("Cancel", role: .cancel) { }
                } message: {
                    let share = (cheat.deficit ?? 0) - (cheat.repay ?? 0)
                    Text("Extra kcal off this day on top of its share of \(Format.kcal(share)); \(Format.kcal((cheat.remaining ?? 0) + (cheat.deficit ?? 0))) of the debt are left before it. The days after it pay the rest.")
                }
            }
            if diary.completed, diary.beforeStart != true, let saved = diary.saving,
               saved.available != nil || saved.blockedBy != nil {
                Button {
                    let kcal = saved.moved > 0 ? saved.moved : saved.available ?? 0
                    saveText = String(Int(kcal.rounded()))
                    saving = true
                } label: {
                    Label("Save calories", systemImage: "arrow.right.circle")
                }
                .disabled(saved.available == nil)
                .alert("Save calories", isPresented: $saving) {
                    TextField("kcal", text: $saveText).keyboardType(.numberPad)
                    Button("Save") {
                        if let kcal = Format.parse(saveText), kcal >= 0 {
                            Task { await change { _ = try await model.api.changeDay(diary.day, DayChange(saveEnergy: kcal)) } }
                        }
                    }
                    Button("Cancel", role: .cancel) { }
                } message: {
                    Text("\(Format.kcal(saved.available)) of the budget are left. What you move is added to the next day's budget, and that day can't save calories itself. 0 takes it back.")
                }
            }
            if diary.beforeStart != true {
                AsyncButton {
                    await change { _ = try await model.api.changeDay(diary.day, DayChange(completed: !diary.completed)) }
                } label: {
                    Label(diary.completed ? "Reopen the day" : "Finish the day", systemImage: diary.completed ? "lock.open" : "checkmark.seal")
                }
            }
        } footer: {
            if diary.beforeStart == true {
                Text("Before the start of the tracking (Settings): shown as it was, it can't be changed.")
            } else if diary.completed, diary.saving?.blockedBy != nil {
                Text("Calories can't be saved two days in a row.")
            } else if diary.completed {
                Text("A finished day can't be changed until it is reopened.")
            } else {
                VStack(alignment: .leading, spacing: 4) {
                    if let holiday = diary.holiday, !holiday.on {
                        if (holiday.raise ?? 0) >= 0.5 {
                            Text("A holiday: the budget rises to what you burn in a day, so you keep your weight.")
                        } else {
                            Text("A holiday needs a calorie limit below what you burn in a day.")
                        }
                    }
                    if let cheat = diary.cheat, !cheat.on, let other = cheat.blockedBy {
                        Text("The cheat meal of \(Days.title(other, today: diary.today)) is within 7 days of this day: only one at a time.")
                    } else if diary.cheat?.on == false {
                        Text("A cheat meal: what the day eats over its budget comes off the budgets of the next 7 days.")
                    }
                }
            }
        }
    }

    /// An entry of a meal (on its own or in a group of foods): tapped it is edited, held it moves.
    @ViewBuilder
    private func entryRow(_ entry: DiaryEntry, group: String, inBundle: Bool, diary: DiaryDay) -> some View {
        Button { sheet = .edit(entry) } label: { EntryRow(entry: entry, waiting: model.waiting(entry)) }
            .buttonStyle(.plain)
            .swipeActions {
                Button("Delete", role: .destructive) { Task { await remove(entry) } }
                if !diary.completed {
                    Button { moving = ([entry.id], group) } label: {
                        Label("Move", systemImage: "arrow.up.arrow.down")
                    }
                    .tint(.indigo)
                }
            }
            .swipeActions(edge: .leading) {
                if !diary.completed {
                    if entry.planned == true && !Days.isAhead(diary.day) {
                        Button { Task { await change { model.logged([try await model.api.eatEntry(entry.id)]) } } } label: {
                            Label("Eaten", systemImage: "checkmark")
                        }
                        .tint(.green)
                    }
                    Button { sheet = .copy(entries: [entry.id], group: group) } label: {
                        Label("Copy", systemImage: "doc.on.doc")
                    }
                    .tint(.accentColor)
                    if inBundle {
                        Button {
                            Task { await change { _ = try await model.api.unbundleEntries(diary.day, EntryUnbundle(entries: [entry.id])) } }
                        } label: {
                            Label("Remove from group", systemImage: "square.slash")
                        }
                        .tint(.orange)
                    } else {
                        Button { sheet = .bundle(group: group, key: nil, chosen: [entry.id], name: "") } label: {
                            Label("Group", systemImage: "square.on.square")
                        }
                        .tint(.purple)
                    }
                }
            }
            // held, the entry lifts and moves within its meal or into another (no menu: it would take the hold)
            .onDrag { drag([entry.id]) } preview: { EntryRow(entry: entry).padding().frame(width: 300) }
    }

    /// A group of foods of a meal: its name and its calories; tapped it is changed, held it moves whole.
    @ViewBuilder
    private func bundleRow(key: String, name: String?, members: [DiaryEntry], group: String, diary: DiaryDay) -> some View {
        Button {
            if !diary.completed {
                sheet = .bundle(group: group, key: key, chosen: members.map(\.id), name: name ?? "")
            }
        } label: {
            BundleRow(name: name, members: members)
        }
        .buttonStyle(.plain)
        .swipeActions {
            if !diary.completed {
                Button { moving = (members.map(\.id), group) } label: {
                    Label("Move", systemImage: "arrow.up.arrow.down")
                }
                .tint(.indigo)
            }
        }
        .swipeActions(edge: .leading) {
            if !diary.completed {
                Button { sheet = .copy(entries: members.map(\.id), group: group) } label: {
                    Label("Copy", systemImage: "doc.on.doc")
                }
                .tint(.accentColor)
                Button {
                    Task { await change { _ = try await model.api.disbandBundle(diary.day, key) } }
                } label: {
                    Label("Disband", systemImage: "square.split.2x1")
                }
                .tint(.orange)
            }
        }
        .onDrag { drag(members.map(\.id)) } preview: {
            BundleRow(name: name, members: members).padding().frame(width: 300)
        }
    }

    /// The entries of a meal group (not the supplements' own), in their order.
    private func groupEntries(_ diary: DiaryDay, _ group: String) -> [DiaryEntry] {
        diary.entries.filter { ($0.mealGroup ?? "") == group && $0.fromStack != true }
    }

    /// Whether an empty meal is skipped ("skipped") or planned to be ("planned"); nil: neither.
    private func skip(_ diary: DiaryDay, _ group: String) -> String? {
        guard groupEntries(diary, group).isEmpty else { return nil }
        return diary.skippedMeals?.first { $0.mealGroup == group }?.state
    }

    /// The user's own meals can be skipped, not Other (nor on a server that does not know of skipping).
    private func canSkip(_ diary: DiaryDay, _ group: String) -> Bool {
        !diary.completed && diary.skippedMeals != nil && diary.mealGroups.contains { $0.key == group }
    }

    /// An empty meal's menu (beside its name): skip it, plan to, or take that back. A later day only plans, an earlier
    /// one is only skipped.
    @ViewBuilder
    private func skipMenu(_ diary: DiaryDay, group: String) -> some View {
        let state = skip(diary, group)
        Menu {
            if diary.day <= diary.today && state != "skipped" {
                Button { mark(diary, group, "skipped") } label: { Label("Skip the meal", systemImage: "nosign") }
            }
            if diary.day >= diary.today && state != "planned" {
                Button { mark(diary, group, "planned") } label: {
                    Label("Plan to skip the meal", systemImage: "calendar.badge.clock")
                }
            }
            if state != nil {
                Button { mark(diary, group, "none") } label: {
                    Label("Don't skip the meal", systemImage: "arrow.uturn.backward")
                }
            }
        } label: {
            Image(systemName: "ellipsis.circle")
        }
        .accessibilityLabel("The meal")
        .textCase(nil)
    }

    /// Asks for the evaluation of the day; its button waits meanwhile, also when the opinion's sheet asked.
    private func evaluate(_ day: String) async {
        guard !evaluating else { return }
        evaluating = true
        await change { _ = try await model.api.evaluate(day) }
        evaluating = false
    }

    private func mark(_ diary: DiaryDay, _ group: String, _ state: String) {
        Task {
            await change {
                _ = try await model.api.changeDay(diary.day, DayChange(skipMeal: MealSkip(mealGroup: group, state: state)))
            }
        }
    }

    /// A meal's menu (beside its name): copy all of it.
    @ViewBuilder
    private func groupMenu(_ entries: [DiaryEntry], group: String, groups: [MealGroup]) -> some View {
        Menu {
            copyMenu(entries.map(\.id), group: group, groups: groups)
            Button {
                sheet = .share(entries: entries.map(\.id), name: groups.first { $0.key == group }?.name ?? group)
            } label: {
                Label("Share…", systemImage: "person.2")
            }
        } label: {
            Image(systemName: "ellipsis.circle")
        }
        .accessibilityLabel("The meal")
        .textCase(nil)
    }

    /// Copying a meal's entries: into a meal of this day (its own too), or to another day.
    @ViewBuilder
    private func copyMenu(_ ids: [String], group: String, groups: [MealGroup]) -> some View {
        Menu {
            Section("This day") {
                ForEach(groups, id: \.key) { target in
                    Button(target.name) { Task { await copy(ids, day: nil, group: target.key) } }
                }
            }
            // on a later day what is copied is planned anyway
            if let day = diary?.day, !Days.isAhead(day) {
                Menu {
                    ForEach(groups, id: \.key) { target in
                        Button(target.name) { Task { await copy(ids, day: nil, group: target.key, planned: true) } }
                    }
                } label: {
                    Label("This day, as planned", systemImage: "calendar.badge.clock")
                }
            }
            // into a meal of today at once; the day shown stays, so more can follow
            if let diary, diary.day != diary.today {
                Menu {
                    ForEach(groups, id: \.key) { target in
                        Button(target.name) { Task { await copy(ids, day: diary.today, group: target.key) } }
                    }
                } label: {
                    Label("Copy to today", systemImage: "arrow.uturn.forward")
                }
                Menu {
                    ForEach(groups, id: \.key) { target in
                        Button(target.name) { Task { await copy(ids, day: diary.today, group: target.key, planned: true) } }
                    }
                } label: {
                    Label("Copy to today, as planned", systemImage: "calendar.badge.clock")
                }
            }
            Button { sheet = .copy(entries: ids, group: group) } label: {
                Label("Another day…", systemImage: "calendar")
            }
        } label: {
            Label("Copy the meal to", systemImage: "doc.on.doc")
        }
    }

    /// The meal groups of the day, then Other (entries of no group).
    private func groups(_ diary: DiaryDay) -> [MealGroup] {
        var groups = diary.mealGroups
        let known = Set(groups.map(\.key))
        for entry in diary.entries where entry.fromStack != true {
            if let key = entry.mealGroup, !known.contains(key), !groups.contains(where: { $0.key == key }) {
                groups.append(MealGroup(key: key, name: key))
            }
        }
        groups.append(MealGroup(key: "", name: String(localized: "Other")))
        return groups
    }

    /// A small iPhone with a zoomed display (320 points): the bar drops the day when its buttons leave too little room, so
    /// the search moves into the menu there.
    private var narrow: Bool { width > 0 && width < 360 }

    @ToolbarContentBuilder
    private var toolbar: some ToolbarContent {
        ToolbarItemGroup(placement: .topBarLeading) {
            Button { move(-1) } label: { Image(systemName: "chevron.left") }
                .accessibilityLabel("The day before")
            Button { move(1) } label: { Image(systemName: "chevron.right") }
                .accessibilityLabel("The day after")
        }
        // the day is what the bar must always show, also on a small iPhone (375 points): two buttons on each side
        // leave it the room (one on the right when `narrow`), and it opens the calendar itself
        ToolbarItem(placement: .principal) {
            Button {
                pickedDate = Days.picker(diary?.day ?? Days.local(Date()))
                picking = true
            } label: {
                HStack(spacing: 4) {
                    Text(diary.map { Days.barTitle($0.day, today: $0.today) } ?? String(localized: "Diary"))
                        .font(.headline).lineLimit(1).minimumScaleFactor(0.7)
                    if !narrow {
                        Image(systemName: "chevron.down").font(.caption2.weight(.semibold)).foregroundStyle(.secondary)
                    }
                }
                .foregroundStyle(Color.primary)
                .contentShape(Rectangle())
            }
            .buttonStyle(.plain)
            .accessibilityHint("Another day")
        }
        ToolbarItemGroup(placement: .topBarTrailing) {
            if !narrow {
                Button { sheet = .search } label: { Image(systemName: "magnifyingglass") }
                    .accessibilityLabel("Search the diary")
            }
            let closed = diary?.completed ?? true
            Menu {
                Group {
                    Button { sheet = .add(group: nil) } label: { Label("Add food", systemImage: "fork.knife") }
                    Button { sheet = .assistant(group: nil) } label: { Label("Log by words or photos", systemImage: "sparkles") }
                    Button { sheet = .exercise(nil) } label: { Label("Add exercise", systemImage: "figure.run") }
                    Button { sheet = .biometric(nil) } label: { Label("Add a measurement", systemImage: "heart.text.square") }
                }
                .disabled(closed)
                if narrow {
                    Divider()
                    Button { sheet = .search } label: { Label("Search the diary", systemImage: "magnifyingglass") }
                }
            } label: {
                Image(systemName: narrow ? "ellipsis.circle" : "plus.circle.fill")
            }
            .disabled(closed && !narrow)
        }
    }

    @ViewBuilder
    private func sheetView(_ sheet: Sheet) -> some View {
        let day = diary?.day ?? Days.local(Date())
        let groups = diary?.mealGroups ?? []
        switch sheet {
        case .add(let group):
            FoodSearchView(mode: .log(day: day, group: group, groups: groups))
        case .edit(let entry):
            EntryEditView(entry: entry, groups: groups, today: diary?.today)
        case .assistant(let group):
            AssistantLogView(day: day, group: group, groups: groups)
        case .exercise(let exercise):
            ExerciseEditView(day: day, exercise: exercise)
        case .biometric(let biometric):
            BiometricEditView(day: day, biometric: biometric)
        case .note:
            NoteEditView(day: day, note: diary?.note ?? "")
        case .opinion:
            let shown = diary?.day ?? day
            OpinionEditView(day: shown, opinion: diary?.opinion ?? "", canEvaluate: !evaluating) {
                evaluateNext = shown
            }
        case .chat:
            DayChatView(day: day)
        case .eat:
            EatView(day: day, today: diary?.today, groups: groups)
        case .search:
            DiarySearchView(groups: diary.map { self.groups($0) } ?? []) { found in self.day = found }
        case .copy(let entries, let group):
            CopyEntriesView(entries: entries, day: day, group: group, groups: groups)
        case .share(let entries, let name):
            ShareView(name: name, entries: entries)
        case .bundle(let group, let key, let chosen, let name):
            BundleEditView(day: day, meal: (diary?.entries ?? []).filter { ($0.mealGroup ?? "") == group && $0.fromStack != true },
                           key: key, original: chosen, chosen: Set(chosen), name: name, originalName: name)
        }
    }

    // MARK: actions

    private func move(_ days: Int) {
        let current = diary?.day ?? day ?? Days.local(Date())
        day = Days.adding(days, to: current)
    }

    private func load() async {
        guard model.signedIn else { return }
        loading = true
        defer { loading = false }
        do {
            // the day the diary was left on (today when it was left on today)
            let loaded = try await model.api.day(day ?? model.diaryDay(today: Days.local(Date())))
            diary = loaded
            if day == nil { day = loaded.day }
            model.showDiary(day: loaded.day, today: loaded.today)
        } catch {
            model.report(error)
        }
    }

    /// Sleeps until the next day start (by this device's clock), then follows the server's today; when the server's day has not
    /// turned yet (another time zone), asks again every quarter of an hour.
    private func waitForDayTurn() async {
        guard let start = diary?.dayStart, let next = Days.nextStart(start, after: Date()) else { return }
        var wait = next.timeIntervalSinceNow + 5
        while !Task.isCancelled {
            try? await Task.sleep(for: .seconds(max(wait, 1)))
            if Task.isCancelled { return }
            if await followToday() { return }
            wait = 15 * 60
        }
    }

    /// When the server's today changed: a diary on the old today goes to the new one, another day only learns it.
    /// - Returns: whether today changed
    @discardableResult
    private func followToday() async -> Bool {
        guard model.signedIn, let shown = diary else { return false }
        guard let fresh = try? await model.api.day(shown.day), fresh.today != shown.today else { return false }
        if shown.day == shown.today {
            day = fresh.today
        } else {
            diary = fresh
        }
        return true
    }

    private func change(_ work: () async throws -> Void) async {
        if await model.attempt(work) {
            await load()
        }
    }

    /// The day's water: a glass more or less, or the amount typed. The answer is the day, as for the supplements.
    private func changeWater(_ change: DayChange) async {
        guard let diary else { return }
        await model.attempt {
            self.diary = try await model.api.changeDay(diary.day, change)
        }
    }

    /// Puts entries into a meal before the unit (an entry or a group of foods) at the place; the rest of the meal keeps
    /// its order. Entries of other meals leave theirs (a group goes whole).
    private func arrange(_ ids: [String], into group: String, units: [EntryUnit], at offset: Int) async {
        guard let diary, !diary.completed else { return }
        let moving = ids.filter { id in diary.entries.contains { $0.id == id && $0.fromStack != true } }
        guard !moving.isEmpty else { return }
        let current = units.flatMap(\.entries).map(\.id)
        let ordered = EntryUnit.placed(units, moving: moving, at: offset)
        guard ordered != current else { return }
        await model.attempt {
            self.diary = try await model.api.arrangeEntries(diary.day, EntryArrange(entries: ordered, mealGroup: group))
        }
    }

    /// The item of entries dragged: on iOS 27 places to drop them over the rows show until the drag ends.
    private func drag(_ ids: [String]) -> NSItemProvider {
        // SwiftUI asks again when the drag ends: only the drag's start shows the places
        dragSource.value = ids
        return NSItemProvider(object: EntryDrag.text(ids) as NSString)
    }

    /// Entries dropped on a row of a meal, before it or after it (on its name: at its end): into a group of foods when the
    /// place is before one of its foods, else among the meal's foods and groups. False when nothing was dragged from the
    /// diary.
    private func dropAt(_ items: [String], row: RowKey, before: Bool) -> Bool {
        dragging = nil
        let ids = EntryDrag.ids(items)
        guard let diary, !diary.completed, !ids.isEmpty else { return false }
        let units = EntryUnit.units(groupEntries(diary, row.group))
        let rows = MealRow.rows(units) + [.add]
        let offset: Int
        if row.row == RowKey.header {
            offset = rows.count - 1
        } else if let index = rows.firstIndex(where: { $0.id == row.row }) {
            offset = before ? index : index + 1
        } else {
            return false
        }
        if let into = MealRow.into(rows, offset) {
            Task { await join(ids, into: row.group, units: units, bundle: into.bundle, at: into.index) }
        } else {
            Task { await arrange(ids, into: row.group, units: units, at: MealRow.unitOffset(rows, offset)) }
        }
        return true
    }

    /// Moves entries (a group of foods whole) to the end of another meal.
    private func move(_ ids: [String], to group: String) async {
        guard let diary else { return }
        let units = EntryUnit.units(groupEntries(diary, group))
        await arrange(ids, into: group, units: units, at: units.count)
    }

    /// Puts entries into a group of foods of the meal at a place among its foods; those not in it join it.
    private func join(_ ids: [String], into group: String, units: [EntryUnit], bundle: String, at index: Int) async {
        guard let diary, !diary.completed else { return }
        let moving = ids.filter { id in diary.entries.contains { $0.id == id && $0.fromStack != true } }
        guard !moving.isEmpty else { return }
        let members = units.first { $0.id == "bundle-" + bundle }?.entries.map(\.id) ?? []
        let joining = moving.filter { !members.contains($0) }
        let current = units.flatMap(\.entries).map(\.id)
        let ordered = EntryUnit.joined(units, moving: moving, bundle: bundle, at: index)
        guard ordered != current || !joining.isEmpty else { return }
        await model.attempt {
            self.diary = try await model.api.arrangeEntries(diary.day, EntryArrange(entries: ordered, mealGroup: group,
                bundle: joining.isEmpty ? nil : bundle, join: joining.isEmpty ? nil : joining))
        }
    }

    /// Copies entries into a group of a day (this one when none), at its end.
    private func copy(_ ids: [String], day: String?, group: String, planned: Bool = false) async {
        guard let diary else { return }
        let copy = EntryCopy(entries: ids, day: day ?? diary.day, mealGroup: group, planned: planned ? true : nil)
        await change { model.logged(try await model.api.copyEntries(copy)) }
    }

    private func remove(_ entry: DiaryEntry) async {
        await change { try await model.api.removeEntry(entry.id) }
    }

    private func take(_ stack: StackOnDay, _ taken: Bool) async {
        guard let diary else { return }
        await model.attempt {
            self.diary = try await model.api.takeStack(diary.day, stack: stack.stack, taken: taken)
        }
    }
}

struct EntryRow: View {
    let entry: DiaryEntry
    /// Not on the server yet, or changed without a connection.
    var waiting = false

    private var planned: Bool { entry.planned == true }

    var body: some View {
        HStack {
            VStack(alignment: .leading, spacing: 2) {
                Text(entry.food.name).lineLimit(2).italic(planned)
                HStack(spacing: 4) {
                    if waiting {
                        Image(systemName: "icloud.slash").accessibilityLabel("Not sent yet")
                    }
                    if planned {
                        Label("Planned", systemImage: "calendar.badge.clock").labelStyle(.titleAndIcon)
                    }
                    Text([entry.amountText, entry.time].compactMap { $0 }.joined(separator: " · "))
                    if entry.stock?.isEmpty == false {
                        Image(systemName: "refrigerator").accessibilityLabel("From the inventory")
                    }
                }
                .font(.caption).foregroundStyle(.secondary)
            }
            Spacer()
            if let energy = entry.energy {
                Text(Format.number(energy, decimals: 0)).monospacedDigit().italic(planned)
                    .foregroundStyle(planned ? .secondary : .primary)
            }
        }
        .contentShape(Rectangle())
    }
}

private struct GroupHeader<Trailing: View>: View {
    let name: String
    let entries: [DiaryEntry]
    /// Whether the meal is "skipped" or "planned" to be.
    let skipped: String?
    @ViewBuilder var trailing: Trailing

    init(name: String, entries: [DiaryEntry], skipped: String? = nil,
         @ViewBuilder trailing: () -> Trailing = { EmptyView() }) {
        self.name = name
        self.entries = entries
        self.skipped = skipped
        self.trailing = trailing()
    }

    var body: some View {
        HStack {
            Text(name)
            Spacer()
            if !entries.isEmpty {
                if let grams = MealGrams.total(entries) {
                    Text(Format.number(grams, decimals: 0) + " g").monospacedDigit().foregroundStyle(.secondary)
                }
                Text(Format.kcal(entries.compactMap(\.energy).reduce(0, +))).monospacedDigit()
            }
            if let skipped {
                Text(skipped == "planned" ? "Planned to skip" : "Skipped")
                    .italic(skipped == "planned").foregroundStyle(.secondary).textCase(nil)
            }
            trailing
        }
    }
}

/// A diary entry dragged in the list: its id as text, marked so that other text dropped there is not taken for one.
enum EntryDrag {
    private static let prefix = "nomd-entry:"

    static func text(_ id: String) -> String { prefix + id }

    /// Several entries dragged together (a group of foods).
    static func text(_ ids: [String]) -> String { prefix + ids.joined(separator: ",") }

    static func ids(_ items: [String]) -> [String] {
        items.filter { $0.hasPrefix(prefix) }.flatMap { $0.dropFirst(prefix.count).split(separator: ",").map(String.init) }
    }
}

/// The entries a drag of the diary carries, kept without redrawing the diary.
@MainActor
final class DragSource {
    var value: [String]?
}

/// Runs `started` when a drag in the view starts and `ended` when it ends, dropped or not (iOS 27; earlier nothing).
private struct DragPhases: ViewModifier {
    let started: () -> Void
    let ended: () -> Void

    func body(content: Content) -> some View {
        if #available(iOS 27, *) {
            content.onDragSessionUpdated { session in
                switch session.phase {
                case .initial: started()
                case .ended, .dataTransferCompleted: ended()
                default: break
                }
            }
        } else {
            content
        }
    }
}

/// A row of a meal in the diary's list.
struct RowKey: Hashable {
    /// The row of a meal's name.
    static let header = "header"

    let group: String
    let row: String
}

/// Where the rows of the diary's list are on the screen (those shown), kept without redrawing the diary.
@MainActor
final class RowFrames {
    var frames: [RowKey: CGRect] = [:]
}

/// Keeps the row's place on the screen in `frames` while it is shown.
private struct RowFrame: ViewModifier {
    let row: RowKey
    let frames: RowFrames

    func body(content: Content) -> some View {
        content
            .onGeometryChange(for: CGRect.self) { $0.frame(in: .global) } action: { frames.frames[row] = $0 }
            .onDisappear { frames.frames[row] = nil }
    }
}

/// Over the diary's list while a food is dragged: each row's upper half takes it before the row, its lower half after
/// it, a meal's name at the meal's end; a line shows where it goes.
private struct DropSlots: View {
    let frames: RowFrames
    let dropped: ([String], RowKey, Bool) -> Bool
    @State private var over: String?

    private struct Slot: Identifiable {
        let row: RowKey
        let before: Bool
        let rect: CGRect
        var id: String { row.group + "|" + row.row + (before ? "|before" : "|after") }
        var line: CGFloat { before ? rect.minY : rect.maxY }
    }

    var body: some View {
        TimelineView(.animation(minimumInterval: 0.1)) { _ in
            GeometryReader { geometry in
                let slots = slots(geometry.frame(in: .global).origin)
                ZStack(alignment: .topLeading) {
                    ForEach(slots) { slot in
                        Color.white.opacity(0.001)
                            .frame(width: slot.rect.width, height: slot.rect.height)
                            .position(x: slot.rect.midX, y: slot.rect.midY)
                            .dropDestination(for: String.self) { items, _ in
                                over = nil
                                return dropped(items, slot.row, slot.before)
                            } isTargeted: { targeted in
                                if targeted { over = slot.id } else if over == slot.id { over = nil }
                            }
                    }
                    if let slot = slots.first(where: { $0.id == over }) {
                        Capsule()
                            .fill(Color.accentColor)
                            .frame(width: slot.rect.width - 32, height: 4)
                            .position(x: slot.rect.midX, y: slot.line)
                            .allowsHitTesting(false)
                    }
                }
                .frame(width: geometry.size.width, height: geometry.size.height, alignment: .topLeading)
            }
        }
    }

    /// Two places per row shown, in the overlay's coordinates (`origin`: where the overlay is on the screen).
    private func slots(_ origin: CGPoint) -> [Slot] {
        frames.frames.flatMap { row, frame -> [Slot] in
            let rect = frame.offsetBy(dx: -origin.x, dy: -origin.y)
            if row.row == RowKey.header { return [Slot(row: row, before: false, rect: rect)] }
            let half = rect.height / 2
            return [Slot(row: row, before: true, rect: CGRect(x: rect.minX, y: rect.minY, width: rect.width, height: half)),
                    Slot(row: row, before: false, rect: CGRect(x: rect.minX, y: rect.midY, width: rect.width, height: half))]
        }
        .sorted { $0.id < $1.id }
    }
}


/// A row of a meal's list: an entry on its own, a group of foods, an entry under its group, or Add food at the end
/// (a row of the list too, so that a meal without foods takes a food dropped on it).
enum MealRow: Identifiable {
    case single(DiaryEntry)
    case bundle(key: String, name: String?, members: [DiaryEntry])
    case member(DiaryEntry)
    case add

    var id: String {
        switch self {
        case .single(let entry), .member(let entry): entry.id
        case .bundle(let key, _, _): "bundle-" + key
        case .add: "add"
        }
    }

    static func rows(_ units: [EntryUnit]) -> [MealRow] {
        units.flatMap { unit -> [MealRow] in
            switch unit {
            case .entry(let entry): [.single(entry)]
            case .bundle(let key, let name, let entries): [.bundle(key: key, name: name, members: entries)] + entries.map { .member($0) }
            }
        }
    }

    /// The group of foods something dropped at a row's place goes into, and its place among the group's foods: a place
    /// just before one of its foods (after its row or between them); `nil` elsewhere.
    static func into(_ rows: [MealRow], _ offset: Int) -> (bundle: String, index: Int)? {
        guard offset < rows.count, case .member = rows[offset] else { return nil }
        var index = 0
        for row in rows[..<offset].reversed() {
            switch row {
            case .member: index += 1
            case .bundle(let key, _, _): return (key, index)
            case .single, .add: return nil
            }
        }
        return nil
    }

    /// The unit before which something dropped at a row's place goes: between a group's entries is after the group.
    static func unitOffset(_ rows: [MealRow], _ offset: Int) -> Int {
        rows.prefix(offset).filter {
            switch $0 {
            case .member, .add: false
            default: true
            }
        }.count
    }
}

/// A group of foods' row: its name (or Group) and the calories of its foods.
struct BundleRow: View {
    let name: String?
    let members: [DiaryEntry]

    var body: some View {
        HStack {
            Label {
                (name.map { Text(verbatim: $0) } ?? Text("Group")).fontWeight(.medium)
            } icon: {
                Image(systemName: "square.on.square")
            }
            .foregroundStyle(Color.accentColor)
            Spacer()
            if let grams = MealGrams.total(members) {
                Text(Format.number(grams, decimals: 0) + " g").monospacedDigit().foregroundStyle(.secondary)
            }
            Text(Format.number(members.compactMap(\.energy).reduce(0, +), decimals: 0)).monospacedDigit()
        }
        .contentShape(Rectangle())
    }
}

/// The weight of foods eaten together (a meal, a group of foods): the sum of their grams, `nil` when none has grams.
enum MealGrams {
    static func total(_ entries: [DiaryEntry]) -> Double? {
        let grams = entries.compactMap(\.grams).reduce(0, +)
        return grams > 0 ? grams : nil
    }
}

/// A group of foods of a meal: its name and which of the meal's foods are in it. A new group starts with the foods
/// chosen; a food of another group brings that group in.
struct BundleEditView: View {
    @Environment(AppModel.self) private var model
    @Environment(\.dismiss) private var dismiss
    let day: String
    let meal: [DiaryEntry]
    let key: String?
    let original: [String]
    @State var chosen: Set<String>
    @State var name: String
    let originalName: String

    var body: some View {
        NomdNavigation {
            Form {
                Section {
                    TextField("Name (optional), e.g. Salad", text: $name)
                }
                Section {
                    ForEach(meal, id: \.id) { entry in
                        Toggle(isOn: Binding(get: { chosen.contains(entry.id) },
                                             set: { on in if on { chosen.insert(entry.id) } else { chosen.remove(entry.id) } })) {
                            VStack(alignment: .leading, spacing: 2) {
                                Text(entry.food.name)
                                Text([entry.amountText, entry.bundle != nil && entry.bundle != key
                                      ? entry.bundleName ?? String(localized: "Group") : nil].compactMap { $0 }.joined(separator: " · "))
                                    .font(.caption).foregroundStyle(.secondary)
                            }
                        }
                    }
                } header: {
                    Text("Foods of the meal")
                } footer: {
                    if chosen.count < 2 { Text("A group needs two foods of the meal.") }
                }
                if let key {
                    Section {
                        Button("Disband the group", role: .destructive) {
                            Task {
                                if await model.attempt({ _ = try await model.api.disbandBundle(day, key) }) { dismiss() }
                            }
                        }
                    }
                }
            }
            .navigationTitle(key == nil ? "Group foods" : "Group")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) { Button("Cancel") { dismiss() } }
                ToolbarItem(placement: .confirmationAction) {
                    AsyncButton("Save") {
                        if await model.attempt({ try await save() }) { dismiss() }
                    }
                    .disabled(chosen.count < 2)
                }
            }
        }
    }

    private func save() async throws {
        let ids = meal.map(\.id).filter { chosen.contains($0) }
        guard let key else {
            _ = try await model.api.bundleEntries(day, EntryBundle(entries: ids, name: name))
            return
        }
        let removed = original.filter { !chosen.contains($0) }
        let added = ids.filter { !original.contains($0) }
        if !removed.isEmpty {
            _ = try await model.api.unbundleEntries(day, EntryUnbundle(entries: removed))
        }
        if !added.isEmpty {
            _ = try await model.api.bundleEntries(day, EntryBundle(entries: ids, name: name))
        } else if name != originalName {
            _ = try await model.api.renameBundle(day, key, BundleChange(name: name))
        }
    }
}

/// Copies entries to a meal of another day (or this one): the day and the meal, the entries' own at first.
struct CopyEntriesView: View {
    @Environment(AppModel.self) private var model
    @Environment(\.dismiss) private var dismiss
    let entries: [String]
    let groups: [MealGroup]
    /// After the copy (the sheet closes itself first).
    var copied: () -> Void = {}
    @State private var date: Date
    @State private var group: String
    @State private var planned = false

    init(entries: [String], day: String, group: String, groups: [MealGroup], copied: @escaping () -> Void = {}) {
        self.entries = entries
        self.groups = groups
        self.copied = copied
        _date = State(initialValue: Days.picker(day))
        _group = State(initialValue: group)
    }

    var body: some View {
        NomdNavigation {
            Form {
                DatePicker("Day", selection: $date, displayedComponents: .date).datePickerStyle(.graphical)
                GroupPicker(groups: groups, group: $group)
                PlannedToggle(planned: $planned, ahead: Days.isAhead(Days.local(date)))
            }
            .navigationTitle(entries.count == 1 ? "Copy the entry" : "Copy the meal")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) { Button("Cancel") { dismiss() } }
                ToolbarItem(placement: .confirmationAction) {
                    AsyncButton("Copy") {
                        let copy = EntryCopy(entries: entries, day: Days.local(date), mealGroup: group,
                                             planned: planned ? true : nil)
                        if await model.attempt({ model.logged(try await model.api.copyEntries(copy)) }) {
                            dismiss()
                            copied()
                        }
                    }
                }
            }
        }
    }
}

/// Eaten, burned, the limit and what is left, with the macronutrients.
struct BudgetView: View {
    let diary: DiaryDay

    var body: some View {
        let budget = diary.budget
        VStack(spacing: 10) {
            HStack(alignment: .firstTextBaseline) {
                VStack(alignment: .leading) {
                    Text(Format.number(budget.left, decimals: 0)).font(.largeTitle.bold()).monospacedDigit()
                        .foregroundStyle((budget.left ?? 0) < 0 ? .red : .primary)
                    Text((budget.left ?? 0) < 0 ? "kcal over" : "kcal left").font(.caption).foregroundStyle(.secondary)
                }
                Spacer()
                VStack(alignment: .trailing, spacing: 2) {
                    Text("Eaten \(Format.kcal(budget.eaten))").monospacedDigit()
                    if budget.burned > 0 {
                        Text("Burned \(Format.kcal(budget.burned))").monospacedDigit()
                    }
                    if let limit = budget.budget ?? budget.limit {
                        Text("Budget \(Format.kcal(limit))").monospacedDigit()
                    }
                }
                .font(.callout).foregroundStyle(.secondary)
            }
            if let limit = budget.budget ?? budget.limit, limit > 0 {
                ProgressView(value: min(budget.eaten, limit), total: limit)
                    .tint(budget.eaten > limit ? .red : .accentColor)
            }
            HStack(alignment: .top) {
                macro("Protein", "protein")
                macro("Carbs", "carbs")
                macro("Fat", "fat")
                macro("Fiber", "fiber")
            }
            if let holiday = diary.holiday, holiday.on {
                Label((holiday.raise ?? 0) >= 0.5
                      ? "Holiday: \(Format.kcal(holiday.raise)) added to the budget, up to what you burn."
                      : "Holiday: the limit is not below what you burn, so the budget stays.", systemImage: "beach.umbrella")
                    .font(.caption).foregroundStyle(.green)
                    .frame(maxWidth: .infinity, alignment: .leading)
            }
            // on a holiday nothing is paid of the debt that is left
            if budget.limit != nil, let cheat = diary.cheat, let day = cheat.day, let until = cheat.until,
               day == diary.day || (cheat.deficit ?? 0) >= 0.5 || (cheat.remaining ?? 0) < 0.5 {
                VStack(alignment: .leading, spacing: 2) {
                    if day == diary.day {
                        Label("Cheat meal: \(Format.kcal(cheat.over)) over the budget, \(Format.kcal(cheat.perDay)) a day off the next 7 days (until \(Days.title(until, today: diary.today))).",
                              systemImage: "gift")
                    } else if (cheat.deficit ?? 0) < 0.5 {
                        Label("Cheat meal of \(Days.title(day, today: diary.today)): paid off.", systemImage: "gift")
                    } else {
                        Label("Cheat meal of \(Days.title(day, today: diary.today)): \(Format.kcal(cheat.deficit)) off this day's budget (until \(Days.title(until, today: diary.today))).",
                              systemImage: "gift")
                        if let repay = cheat.repay, repay >= 0.5 {
                            Text("\(Format.kcal(repay)) of it repaid early on this day.")
                        }
                    }
                }
                .font(.caption).foregroundStyle(.orange)
                .frame(maxWidth: .infinity, alignment: .leading)
            }
            if budget.limit != nil, let saved = diary.saving {
                if saved.received >= 0.5 {
                    savingNote("\(Format.kcal(saved.received)) saved on the day before are added to the budget.")
                }
                if diary.completed, saved.moved >= 0.5 {
                    savingNote("\(Format.kcal(saved.moved)) saved for the next day.")
                }
            }
            if diary.completed {
                Label("Finished", systemImage: "checkmark.seal.fill").font(.caption).foregroundStyle(.green)
                    .frame(maxWidth: .infinity, alignment: .leading)
            }
        }
        .padding(.vertical, 4)
    }

    /// Calories saved: those the day before moved here, or those this day moved on.
    private func savingNote(_ text: LocalizedStringKey) -> some View {
        Label(text, systemImage: "arrow.right.circle").font(.caption).foregroundStyle(.green)
            .frame(maxWidth: .infinity, alignment: .leading)
    }

    /// A macronutrient's grams, with its target and a bar toward it when it has one; orange outside its limits.
    private func macro(_ name: LocalizedStringKey, _ code: String) -> some View {
        let amount = diary.totals.value(code) ?? 0
        let target = diary.budget.macros?.first { $0.nutrient == code }
        let high = target?.above.map { amount > $0 } ?? false
        let low = target.map { $0.belowNow && ($0.below.map { amount < $0 } ?? false) } ?? false
        return VStack(spacing: 3) {
            Text(Format.number(diary.totals.value(code), decimals: 0) + " g").font(.headline).monospacedDigit()
                .lineLimit(1).minimumScaleFactor(0.6)
                .foregroundStyle(high || low ? .orange : .primary)
            if let goal = target?.target, goal > 0 {
                Text("of \(Format.number(goal, decimals: 0)) g").font(.caption2).monospacedDigit().lineLimit(1).minimumScaleFactor(0.6)
                    .foregroundStyle(.secondary)
                ProgressView(value: min(amount, goal), total: goal)
                    .tint(high || low ? .orange : .accentColor)
            }
            Text(name).font(.caption2).lineLimit(1).minimumScaleFactor(0.6).foregroundStyle(.secondary)
        }
        .frame(maxWidth: .infinity)
    }
}

/// The water's bar: the water drunk in full color, the known water of the food lighter, the estimated water lightest.
private struct WaterBar: View {
    let drunk: Double
    let food: Double
    let estimated: Double
    let goal: Double
    let tint: Color

    var body: some View {
        GeometryReader { geometry in
            let scale = geometry.size.width / max(goal, drunk + food + estimated, 1)
            ZStack(alignment: .leading) {
                Capsule().fill(Color.secondary.opacity(0.2))
                Capsule().fill(tint.opacity(0.25)).frame(width: (drunk + food + estimated) * scale)
                Capsule().fill(tint.opacity(0.5)).frame(width: (drunk + food) * scale)
                Capsule().fill(tint).frame(width: drunk * scale)
            }
        }
        .frame(height: 4)
        .accessibilityHidden(true)
    }
}

/// The day's water against its goal: a bar, a glass more or less, and the amount typed. The goal is the user's own (Profile)
/// or recommended from the body; a finished day can't be changed.
struct WaterView: View {
    let diary: DiaryDay
    let add: (Double) -> Void
    let set: (Double) -> Void
    @State private var entering = false
    @State private var text = ""
    /// Adding (or taking off, when false) an amount typed.
    @State private var changing: Bool?
    @State private var amountText = ""

    /// The sizes the menu beside the glass offers, ml (as the web's).
    private static let presets: [Double] = [100, 200, 330, 500, 750, 1000]

    var body: some View {
        let water = diary.water
        // the water in the food and drinks counts toward the goal too, as in the web's water bar
        let food = max(0, water.food ?? 0)
        let estimated = max(0, water.estimated ?? 0)
        let total = water.amount + food + estimated
        let short = diary.completed && total < water.goal
        VStack(alignment: .leading, spacing: 8) {
            HStack(alignment: .firstTextBaseline) {
                Label("Water", systemImage: "drop.fill").foregroundStyle(short ? .orange : .teal)
                Spacer()
                Text("\(Format.number(total, decimals: 0)) of \(Format.number(water.goal, decimals: 0)) ml")
                    .monospacedDigit().foregroundStyle(.secondary)
            }
            WaterBar(drunk: water.amount, food: food, estimated: estimated, goal: water.goal, tint: short ? .orange : .teal)
            if food + estimated > 0 {
                let drunkText = Format.number(water.amount, decimals: 0)
                let foodText = Format.number(food + estimated, decimals: 0)
                Group {
                    if estimated > 0 {
                        Text("\(drunkText) ml logged + \(foodText) ml in food and drinks, \(Format.number(estimated, decimals: 0)) ml of it estimated")
                    } else {
                        Text("\(drunkText) ml logged + \(foodText) ml in food and drinks")
                    }
                }
                .font(.caption2).foregroundStyle(.secondary)
            }
            if water.goalAutomatic {
                Text("The goal is recommended from your body. Set your own under Body and daily energy.")
                    .font(.caption2).foregroundStyle(.secondary)
            }
            HStack {
                Button {
                    add(-water.glass)
                } label: {
                    Image(systemName: "minus").waterButton()
                }
                .accessibilityLabel(Text("Take off a glass"))
                .disabled(diary.completed || water.amount <= 0)
                Spacer()
                Button {
                    add(water.glass)
                } label: {
                    // no Label: a list gives its icon the width of the rows' icon column
                    HStack(spacing: 6) {
                        Image(systemName: "drop")
                        Text("+\(Format.number(water.glass, decimals: 0)) ml").lineLimit(1).minimumScaleFactor(0.7)
                    }
                    .waterButton()
                }
                .accessibilityLabel(Text("Add a glass"))
                .disabled(diary.completed)
                Menu {
                    ForEach(Self.presets.filter { abs($0 - water.glass) >= 1 }, id: \.self) { ml in
                        Button("+\(Format.number(ml, decimals: 0)) ml") { add(ml) }
                    }
                    Divider()
                    Button("Add another amount…") {
                        amountText = Format.number(water.glass, decimals: 0)
                        changing = true
                    }
                    Button("Remove another amount…") {
                        amountText = Format.number(min(water.glass, water.amount), decimals: 0)
                        changing = false
                    }
                    .disabled(water.amount <= 0)
                } label: {
                    Image(systemName: "chevron.down").waterButton()
                }
                .accessibilityLabel(Text("Other amounts"))
                .disabled(diary.completed)
                Spacer()
                Button {
                    text = water.amount > 0 ? Format.number(water.amount, decimals: 0) : ""
                    entering = true
                } label: {
                    Image(systemName: "pencil").waterButton()
                }
                .accessibilityLabel(Text("Set the amount drunk"))
                .disabled(diary.completed)
            }
            .buttonStyle(.bordered)
        }
        .padding(.vertical, 4)
        .alert("Water drunk", isPresented: $entering) {
            TextField("ml", text: $text).keyboardType(.numberPad)
            Button("Save") {
                if let ml = Double(text.trimmingCharacters(in: .whitespaces)), ml >= 0 { set(ml) }
            }
            Button("Cancel", role: .cancel) { }
        } message: {
            Text("Millilitres drunk on this day.")
        }
        .alert(changing == false ? LocalizedStringKey("Remove water") : LocalizedStringKey("Add water"),
               isPresented: Binding(get: { changing != nil }, set: { if !$0 { changing = nil } })) {
            TextField("ml", text: $amountText).keyboardType(.numberPad)
            Button(changing == false ? LocalizedStringKey("Remove") : LocalizedStringKey("Add")) {
                if let ml = Double(amountText.trimmingCharacters(in: .whitespaces)), ml >= 1 {
                    // never more off than was drunk
                    add(changing == false ? -min(ml, water.amount) : min(ml, 20000))
                }
                changing = nil
            }
            Button("Cancel", role: .cancel) { changing = nil }
        } message: {
            Text(changing == false ? LocalizedStringKey("Millilitres to take off this day.") : LocalizedStringKey("Millilitres to add to this day."))
        }
    }
}

/// The symbols are of different heights, and so would be the buttons around them.
private struct WaterButtonSize: ViewModifier {
    @ScaledMetric private var height = 24.0

    func body(content: Content) -> some View { content.frame(minWidth: 20).frame(height: height) }
}

private extension View {
    func waterButton() -> some View { modifier(WaterButtonSize()) }
}

// MARK: editing an entry

struct EntryEditView: View {
    @Environment(AppModel.self) private var model
    @Environment(\.dismiss) private var dismiss
    let entry: DiaryEntry
    let groups: [MealGroup]
    /// The user's today, for Copy to today (not offered on today itself).
    var today: String? = nil
    @State private var amount: Double?
    @State private var portion: String?
    @State private var group: String
    @State private var time: String
    @State private var planned: Bool
    @State private var copying = false
    @State private var replacing = false
    @State private var fromStock: Bool
    /// The food is at home, so the entry can take from it.
    @State private var atHome = false

    init(entry: DiaryEntry, groups: [MealGroup], today: String? = nil) {
        self.entry = entry
        self.groups = groups
        self.today = today
        _amount = State(initialValue: entry.amount)
        _portion = State(initialValue: entry.portion)
        _group = State(initialValue: entry.mealGroup ?? "")
        _time = State(initialValue: entry.time ?? "")
        _planned = State(initialValue: entry.planned == true)
        _fromStock = State(initialValue: entry.notFromStock != true)
    }

    var body: some View {
        NomdNavigation {
            Form {
                Section {
                    Text(entry.food.name).font(.headline)
                    if !entry.food.subtitle.isEmpty {
                        Text(entry.food.subtitle).font(.caption).foregroundStyle(.secondary)
                    }
                }
                AmountSection(food: entry.food, amount: $amount, portion: $portion)
                if atHome || entry.stock?.isEmpty == false {
                    Section {
                        if let stock = entry.stock, !stock.isEmpty {
                            Text("From the inventory: \(StockText.taken(stock, food: entry.food))").foregroundStyle(.secondary)
                        }
                        Toggle("Take from the inventory", isOn: $fromStock)
                    }
                }
                Section {
                    GroupPicker(groups: groups, group: $group)
                    TimeField(time: $time)
                    PlannedToggle(planned: Binding(get: { planned }, set: { now in
                        // eaten now: the time is now on today, to be changed if it was earlier
                        if !now && planned && entry.day == Days.local(Date()) { time = Days.timeNow() }
                        planned = now
                    }), ahead: Days.isAhead(entry.day))
                }
                Section {
                    NavigationLink("The food") { FoodDetailView(id: entry.food.id) }
                    Button("Copy to another day or meal") { copying = true }
                    if let today, today != entry.day {
                        // into a meal of today at once; the day shown stays
                        Menu("Copy to today") {
                            ForEach(groups.filter { !$0.key.isEmpty }, id: \.key) { target in
                                Button(target.name) { Task { await copyToToday(today, group: target.key) } }
                            }
                            Button("Other") { Task { await copyToToday(today, group: "") } }
                        }
                        Menu("Copy to today, as planned") {
                            ForEach(groups.filter { !$0.key.isEmpty }, id: \.key) { target in
                                Button(target.name) { Task { await copyToToday(today, group: target.key, planned: true) } }
                            }
                            Button("Other") { Task { await copyToToday(today, group: "", planned: true) } }
                        }
                    }
                    Button("Replace food…") { replacing = true }
                    AsyncButton {
                        if await model.attempt({ try await model.api.removeEntry(entry.id) }) { dismiss() }
                    } label: {
                        Text("Delete").foregroundStyle(.red)
                    }
                }
            }
            .navigationTitle("Entry")
            .navigationBarTitleDisplayMode(.inline)
            .task {
                guard entry.food.kind != .recipe, !model.waiting(entry) else { return }
                atHome = (try? await model.api.stock(food: entry.food.id))?.items.isEmpty == false
            }
            .keepsDraft(draftKey, title: entry.food.name, value: Draft(amount: amount, portion: portion, group: group, time: time, planned: planned)) { draft in
                amount = draft.amount
                portion = draft.portion
                group = draft.group
                time = draft.time
                planned = draft.planned
            }
            .toolbar {
                ToolbarItem(placement: .cancellationAction) { Button("Cancel") { Drafts.remove(draftKey); dismiss() } }
                ToolbarItem(placement: .confirmationAction) {
                    AsyncButton("Save") { await save() }.disabled((amount ?? 0) <= 0)
                }
            }
            .sheet(isPresented: $copying) {
                CopyEntriesView(entries: [entry.id], day: entry.day, group: entry.mealGroup ?? "", groups: groups) {
                    dismiss()
                }
            }
            .sheet(isPresented: $replacing) {
                FoodSearchView(mode: .replace(count: 1) { food in
                    Task {
                        if await model.attempt({
                            _ = try await model.api.replaceFood(EntryReplace(entries: [entry.id], food: food.id))
                        }) {
                            dismiss()
                        }
                    }
                })
            }
        }
    }

    /// The fields kept while they are not saved.
    private struct Draft: Codable, Equatable {
        var amount: Double?
        var portion: String?
        var group: String
        var time: String
        var planned: Bool
    }

    private var draftKey: String { "entry." + entry.id }

    private func copyToToday(_ today: String, group: String, planned: Bool = false) async {
        let copy = EntryCopy(entries: [entry.id], day: today, mealGroup: group, planned: planned ? true : nil)
        if await model.attempt({ model.logged(try await model.api.copyEntries(copy)) }) { dismiss() }
    }

    private func save() async {
        guard let amount else { return }
        let change = EntryChange(amount: amount, portion: portion ?? "", time: time.isEmpty ? "" : time, mealGroup: group,
                                 planned: planned)
        let switched = fromStock == (entry.notFromStock == true)
        if await model.attempt({ model.logged([try await model.api.changeEntry(entry.id, change)]) }) {
            if switched { await model.attempt { _ = try await model.api.setFromStock(entry.id, fromStock) } }
            model.inventoryChanged()
            Drafts.remove(draftKey)
            dismiss()
        }
    }
}

/// The amount and its portion (grams, units or a portion of the food), with what it comes to.
struct AmountSection: View {
    let food: FoodSummary
    @Binding var amount: Double?
    @Binding var portion: String?

    var body: some View {
        Section {
            NumberField(title: "Amount", value: $amount)
            Picker("Unit", selection: $portion) {
                Text(food.baseUnit).tag(String?.none)
                ForEach(food.portions, id: \.key) { portion in
                    Text(portion.name + (portion.grams.map { " (" + Format.grams($0) + ")" } ?? "")).tag(portion.key)
                }
            }
        } footer: {
            if let amount, let factor = food.factor(amount: amount, portion: portion) {
                let grams = food.grams(amount: amount, portion: portion)
                VStack(alignment: .leading) {
                    if let grams { Text(Format.grams(grams)) }
                    if food.energy != nil {
                        MacroLine(energy: food.energy.map { $0 * factor }, protein: food.protein.map { $0 * factor },
                                  carbs: food.carbs.map { $0 * factor }, fat: food.fat.map { $0 * factor })
                    }
                }
            }
        }
    }
}

/// Whether an entry is planned, not eaten yet: always on a day ahead.
struct PlannedToggle: View {
    @Binding var planned: Bool
    let ahead: Bool

    var body: some View {
        Toggle(isOn: Binding(get: { planned || ahead }, set: { planned = $0 })) {
            Text("Planned")
            if ahead { Text("Food on a later day is planned until you eat it.") }
        }
        .disabled(ahead)
    }
}

struct GroupPicker: View {
    let groups: [MealGroup]
    @Binding var group: String

    var body: some View {
        Picker("Meal", selection: $group) {
            ForEach(groups, id: \.key) { Text($0.name).tag($0.key) }
            Text("Other").tag("")
        }
    }
}

/// A time of the day (`08:15`), or none.
struct TimeField: View {
    @Binding var time: String

    var body: some View {
        HStack {
            Toggle("Time", isOn: Binding(get: { !time.isEmpty }, set: { time = $0 ? Days.timeNow() : "" }))
            if !time.isEmpty {
                DatePicker("", selection: Binding(get: { date }, set: { time = Self.text($0) }), displayedComponents: .hourAndMinute)
                    .labelsHidden()
            }
        }
    }

    private var date: Date {
        let parts = time.split(separator: ":").compactMap { Int($0) }
        return Foundation.Calendar.current.date(bySettingHour: parts.first ?? 12, minute: parts.count > 1 ? parts[1] : 0, second: 0, of: Date()) ?? Date()
    }

    private static func text(_ date: Date) -> String {
        let parts = Foundation.Calendar.current.dateComponents([.hour, .minute], from: date)
        return String(format: "%02d:%02d", parts.hour ?? 0, parts.minute ?? 0)
    }
}

// MARK: the note, exercise, measurements

struct NoteEditView: View {
    @Environment(AppModel.self) private var model
    @Environment(\.dismiss) private var dismiss
    let day: String
    @State var note: String

    private var draftKey: String { "note." + day }

    var body: some View {
        NomdNavigation {
            Form {
                TextField("A note of the day", text: $note, axis: .vertical).lineLimit(4...12)
            }
            .navigationTitle("Note")
            .navigationBarTitleDisplayMode(.inline)
            .keepsDraft(draftKey, title: "", value: note) { note = $0 }
            .toolbar {
                ToolbarItem(placement: .cancellationAction) { Button("Cancel") { Drafts.remove(draftKey); dismiss() } }
                ToolbarItem(placement: .confirmationAction) {
                    AsyncButton("Save") {
                        if await model.attempt({ _ = try await model.api.changeDay(day, DayChange(note: note)) }) {
                            Drafts.remove(draftKey)
                            dismiss()
                        }
                    }
                }
            }
        }
    }
}

/// What the user tells the evaluator about the day: kept on it, and the day evaluated with it at once if they want.
struct OpinionEditView: View {
    @Environment(AppModel.self) private var model
    @Environment(\.dismiss) private var dismiss
    let day: String
    @State var opinion: String
    let canEvaluate: Bool
    /// Asks for the evaluation of the day, before the sheet closes itself.
    let evaluate: () -> Void

    private var draftKey: String { "opinion." + day }

    var body: some View {
        NomdNavigation {
            Form {
                Section {
                    TextField("My opinion", text: $opinion, axis: .vertical).lineLimit(4...12)
                } footer: {
                    Text("Tell the evaluator how you see the day: why you ate what you did, how you felt, or what you think of the last evaluation. It is kept on the day and read by every evaluation of it.")
                }
                Section {
                    AsyncButton {
                        await save(then: evaluate)
                    } label: {
                        Label("Save and evaluate", systemImage: "sparkles")
                    }
                    .disabled(!canEvaluate)
                }
            }
            .navigationTitle("My opinion")
            .navigationBarTitleDisplayMode(.inline)
            .keepsDraft(draftKey, title: "", value: opinion) { opinion = $0 }
            .toolbar {
                ToolbarItem(placement: .cancellationAction) { Button("Cancel") { Drafts.remove(draftKey); dismiss() } }
                ToolbarItem(placement: .confirmationAction) { AsyncButton("Save") { await save() } }
            }
        }
    }

    private func save(then: () -> Void = {}) async {
        guard await model.attempt({ _ = try await model.api.changeDay(day, DayChange(opinion: opinion)) }) else { return }
        Drafts.remove(draftKey)
        then()
        dismiss()
    }
}

struct ExerciseEditView: View {
    @Environment(AppModel.self) private var model
    @Environment(\.dismiss) private var dismiss
    let day: String
    let exercise: Exercise?
    @State private var query = ""
    @State private var activities: [Activity] = []
    @State private var activity: Activity?
    @State private var minutes: Double?
    @State private var energy: Double?
    @State private var time = ""

    init(day: String, exercise: Exercise?) {
        self.day = day
        self.exercise = exercise
        _minutes = State(initialValue: exercise?.minutes)
        _energy = State(initialValue: exercise?.energy)
        _time = State(initialValue: exercise?.time ?? "")
    }

    var body: some View {
        NomdNavigation {
            Form {
                Section("Activity") {
                    if let activity {
                        HStack {
                            Text(activity.description)
                            Spacer()
                            Button("Change") { self.activity = nil }
                        }
                    } else if let exercise, query.isEmpty {
                        Text(exercise.name ?? String(localized: "Exercise"))
                    }
                    if activity == nil {
                        TextField("Search activities (running, cycling…)", text: $query)
                        ForEach(activities, id: \.code) { item in
                            Button {
                                activity = item
                                query = ""
                            } label: {
                                VStack(alignment: .leading) {
                                    Text(item.description).foregroundStyle(.primary)
                                    Text(item.heading + " · MET " + Format.number(item.met)).font(.caption).foregroundStyle(.secondary)
                                }
                            }
                        }
                    }
                }
                Section {
                    NumberField(title: "Minutes", value: $minutes, unit: "min")
                    NumberField(title: "Energy", value: $energy, unit: "kcal")
                    TimeField(time: $time)
                } footer: {
                    Text("Leave the energy empty to have it counted from the activity, the minutes and your weight.")
                }
            }
            .navigationTitle(exercise == nil ? "Exercise" : "Change exercise")
            .navigationBarTitleDisplayMode(.inline)
            .keepsDraft(draftKey, title: "", value: Draft(activity: activity, minutes: minutes, energy: energy, time: time)) { draft in
                activity = draft.activity
                minutes = draft.minutes
                energy = draft.energy
                time = draft.time
            }
            .toolbar {
                ToolbarItem(placement: .cancellationAction) { Button("Cancel") { Drafts.remove(draftKey); dismiss() } }
                ToolbarItem(placement: .confirmationAction) {
                    AsyncButton("Save") { await save() }
                        .disabled(exercise == nil && (activity == nil || minutes == nil))
                }
            }
            .task(id: query) {
                guard query.count >= 2 else { activities = []; return }
                try? await Task.sleep(for: .milliseconds(300))
                if let found = try? await model.api.activities(query) { activities = found }
            }
        }
    }

    /// The fields kept while they are not saved.
    private struct Draft: Codable, Equatable {
        var activity: Activity?
        var minutes: Double?
        var energy: Double?
        var time: String
    }

    private var draftKey: String { "exercise." + (exercise?.id ?? "new-" + day) }

    private func save() async {
        let input = ExerciseInput(activity: activity?.code, minutes: minutes, time: time.isEmpty ? nil : time,
                                  energy: activity != nil && energy == exercise?.energy ? nil : energy)
        let ok = await model.attempt {
            if let exercise {
                _ = try await model.api.changeExercise(exercise.id, input)
            } else {
                _ = try await model.api.addExercise(day, input)
            }
        }
        if ok {
            Drafts.remove(draftKey)
            dismiss()
        }
    }
}

struct BiometricEditView: View {
    @Environment(AppModel.self) private var model
    @Environment(\.dismiss) private var dismiss
    let day: String
    let biometric: Biometric?
    @State private var metric: String
    @State private var value: Double?
    @State private var photo: [Data] = []
    @State private var isPrivate: Bool
    @State private var revealed = false
    @State private var askingToReveal = false

    init(day: String, biometric: Biometric?) {
        self.day = day
        self.biometric = biometric
        _metric = State(initialValue: biometric?.metric ?? "weight")
        _value = State(initialValue: biometric?.value)
        _isPrivate = State(initialValue: biometric?.private ?? false)
    }

    var body: some View {
        NomdNavigation {
            Form {
                Section {
                    Picker("Measurement", selection: $metric) {
                        ForEach((model.catalog?.metrics ?? []).filter(\.manual), id: \.code) { metric in
                            Text(metric.name).tag(metric.code)
                        }
                    }
                    .disabled(biometric != nil)
                    if metric == "body_photo" {
                        if let biometric, biometric.hasPhoto {
                            if biometric.private == true && !revealed {
                                Button { askingToReveal = true } label: { Label("Show the photo", systemImage: "eye") }
                            } else {
                                BodyPhotoView(id: biometric.id)
                            }
                        } else {
                            #if canImport(UIKit)
                            PhotoStrip(photos: $photo)
                            PhotoButton(multiple: false, add: { photo = $0 }) { Label("Photo", systemImage: "camera") }
                            #endif
                        }
                    } else {
                        NumberField(title: "Value", value: $value, unit: model.metric(metric)?.unit)
                    }
                }
                if metric == "body_photo" {
                    Section {
                        Toggle("Private", isOn: $isPrivate)
                    } footer: {
                        Text("No thumbnail in the diary: the photo shows only when you open it.")
                    }
                }
            }
            .navigationTitle("Measurement")
            .navigationBarTitleDisplayMode(.inline)
            .keepsDraft(draftKey, title: "", value: Draft(metric: metric, value: value, isPrivate: isPrivate)) { draft in
                metric = draft.metric
                value = draft.value
                isPrivate = draft.isPrivate
            }
            .alert("This photo is private. Show it now? Make sure nobody else can see your screen.", isPresented: $askingToReveal) {
                Button("Show") { revealed = true }
                Button("Cancel", role: .cancel) {}
            }
            .toolbar {
                ToolbarItem(placement: .cancellationAction) { Button("Cancel") { Drafts.remove(draftKey); dismiss() } }
                ToolbarItem(placement: .confirmationAction) {
                    AsyncButton("Save") { await save() }
                        .disabled(metric == "body_photo" ? photo.isEmpty && biometric == nil : value == nil)
                }
            }
        }
    }

    /// The fields kept while they are not saved (a photo is not).
    private struct Draft: Codable, Equatable {
        var metric: String
        var value: Double?
        var isPrivate: Bool
    }

    private var draftKey: String { "biometric." + (biometric?.id ?? "new-" + day) }

    private func save() async {
        let isPhoto = metric == "body_photo"
        let input = BiometricInput(metric: metric, value: isPhoto ? nil : value, photo: photo.first, private: isPhoto ? isPrivate : nil)
        let ok = await model.attempt {
            if let biometric {
                _ = try await model.api.changeBiometric(biometric.id, input)
            } else {
                _ = try await model.api.addBiometric(day, input)
            }
        }
        if ok {
            Drafts.remove(draftKey)
            dismiss()
        }
    }
}

/// A body photo in the diary's row: its thumbnail, or a closed eye when it is private.
struct BodyPhotoThumbnail: View {
    let biometric: Biometric

    var body: some View {
        if biometric.private == true {
            RoundedRectangle(cornerRadius: 6).fill(.quaternary)
                .overlay(Image(systemName: "eye.slash").foregroundStyle(.secondary))
                .frame(width: 36, height: 36)
                .accessibilityLabel("Private photo")
        } else {
            ServerPhoto(source: .biometric(biometric.id), size: 36)
        }
    }
}

/// A body photo whole, as large as the form allows.
struct BodyPhotoView: View {
    @Environment(AppModel.self) private var model
    let id: String
    @State private var data: Data?

    var body: some View {
        Group {
            #if canImport(UIKit)
            if let data, let image = UIImage(data: data) {
                Image(uiImage: image).resizable().scaledToFit()
                    .clipShape(RoundedRectangle(cornerRadius: 8))
            } else {
                ProgressView().frame(maxWidth: .infinity, minHeight: 120)
            }
            #else
            EmptyView()
            #endif
        }
        .frame(maxWidth: .infinity, maxHeight: 420)
        .task(id: id) { data = await model.photo(biometric: id) }
    }
}

/// Over the diary while the server can't be reached or changes wait: what the diary shows, how many changes wait, and
/// a button that tries to send them now.
struct OfflineBanner: View {
    @Environment(AppModel.self) private var model
    let reload: () async -> Void

    var body: some View {
        VStack(alignment: .leading, spacing: 6) {
            Label(model.offline ? "No connection to the server" : "Sending changes",
                  systemImage: model.offline ? "wifi.slash" : "arrow.triangle.2.circlepath")
                .font(.subheadline.weight(.semibold))
            if model.offline {
                Text("The diary shows the day as it was last loaded, with your changes. They are kept on this iPhone and sent when the connection is back.")
                    .font(.caption).foregroundStyle(.secondary)
            }
            if !model.pending.isEmpty {
                HStack {
                    Text("Changes waiting: \(model.pending.count)").font(.caption)
                    Spacer()
                    AsyncButton("Try again") {
                        await model.sendWaiting()
                        await reload()
                    }
                    .font(.caption)
                }
            }
        }
    }
}
