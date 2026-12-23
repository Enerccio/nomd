import NomdClient
import NomdProtocol
import SwiftUI

/// What the users of the server share: the offers waiting for the user's answer, and what they offered.
struct SharingView: View {
    @Environment(AppModel.self) private var model
    @State private var shares: Shares?
    @State private var looking: Share?

    var body: some View {
        List {
            if let shares {
                Section("Offered to you") {
                    if shares.received.isEmpty {
                        Text("Nothing waits for your answer.").foregroundStyle(.secondary)
                    }
                    ForEach(shares.received, id: \.id) { share in
                        Button { looking = share } label: { row(share, received: true) }.foregroundStyle(.primary)
                    }
                }
                Section {
                    if shares.sent.isEmpty {
                        Text("You have shared nothing yet.").foregroundStyle(.secondary)
                    }
                    ForEach(shares.sent, id: \.id) { share in
                        VStack(alignment: .leading, spacing: 6) {
                            row(share, received: false)
                            if let food = share.food, share.changed == true || share.status == "declined" {
                                AsyncButton(share.status == "declined" ? "Offer again" : "Send update") {
                                    await change { _ = try await model.api.share(ShareInput(to: share.person.login, food: food)) }
                                }
                                .buttonStyle(.bordered)
                            }
                        }
                        .swipeActions {
                            Button(share.status == "pending" ? "Withdraw" : "Remove", role: .destructive) {
                                Task { await change { try await model.api.withdrawShare(share.id) } }
                            }
                        }
                    }
                } header: {
                    Text("Shared by you")
                } footer: {
                    Text("Share a food or a recipe from its page, or a meal from its menu in the diary.")
                }
            } else {
                ProgressView().frame(maxWidth: .infinity)
            }
        }
        .navigationTitle("Sharing")
        .refreshable { await load() }
        .task { await load() }
        .sheet(item: $looking, onDismiss: { Task { await load() } }) { OfferView(share: $0) }
    }

    private func row(_ share: Share, received: Bool) -> some View {
        VStack(alignment: .leading, spacing: 2) {
            Label(share.name, systemImage: SharingLabels.icon(share.kind))
            Group {
                if received {
                    Text("From \(share.person.name)")
                } else {
                    Text("To \(share.person.name)") + Text(verbatim: " · ") + Text(SharingLabels.status(share.status))
                }
                if received && share.update { Text("A newer version of what you accepted") }
                if share.changed == true { Text("Changed since you shared it") }
            }
            .font(.caption).foregroundStyle(.secondary)
            if let message = share.message { Text(message).font(.callout) }
        }
    }

    private func change(_ work: () async throws -> Void) async {
        await model.attempt(work)
        await load()
    }

    private func load() async {
        do {
            let loaded = try await model.api.shares()
            shares = loaded
            model.offersWaiting = loaded.received.count
        } catch {
            model.report(error)
        }
    }
}

extension Share: Identifiable {}

enum SharingLabels {
    static func icon(_ kind: String) -> String {
        switch kind {
        case "recipe": "frying.pan"
        case "supplement": "pills"
        case "meal": "fork.knife"
        default: "carrot"
        }
    }

    static func status(_ status: String) -> LocalizedStringKey {
        switch status {
        case "accepted": "Accepted"
        case "declined": "Declined"
        default: "Waiting for an answer"
        }
    }
}

/// An offer to the user, looked at before it is accepted: its values, its foods and which of them the user has.
struct OfferView: View {
    @Environment(AppModel.self) private var model
    @Environment(\.dismiss) private var dismiss
    let share: Share
    @State private var look: ShareLook?
    @State private var date = Date()
    @State private var group = ""
    @State private var planned = false

    var body: some View {
        NomdNavigation {
            Form {
                Section {
                    Label(share.name, systemImage: SharingLabels.icon(share.kind)).font(.headline)
                    Text("From \(share.person.name)").foregroundStyle(.secondary)
                    if let message = share.message { Text(message) }
                }
                if let look {
                    content(look)
                } else {
                    ProgressView().frame(maxWidth: .infinity)
                }
            }
            .navigationTitle("Offered to you")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) { Button("Cancel") { dismiss() } }
            }
            .task { await load() }
        }
    }

    @ViewBuilder
    private func content(_ look: ShareLook) -> some View {
        Section(share.kind == "meal" ? "All of it" : look.perUnit ? "In one unit" : "In 100 g") {
            ForEach(look.nutrients.filter { ["energy", "protein", "carbs", "fat"].contains($0.code) }, id: \.code) { value in
                ValueRow(title: model.nutrientName(value.code), value: model.nutrientValue(value.code, value.value))
            }
        }
        if !look.parts.isEmpty {
            Section(share.kind == "meal" ? "Foods" : "Ingredients") {
                ForEach(Array(look.parts.enumerated()), id: \.offset) { _, part in
                    VStack(alignment: .leading, spacing: 2) {
                        HStack {
                            Text(part.name)
                            Spacer()
                            Text(part.perUnit ? Format.number(part.amount) + " " + (part.unitName ?? "×") : Format.grams(part.amount))
                                .foregroundStyle(.secondary).monospacedDigit()
                        }
                        Text(part.copied ? "Will be added to your foods" : "You have it").font(.caption).foregroundStyle(.secondary)
                    }
                }
            }
        }
        if let notes = look.notes, !notes.isEmpty {
            Section("Notes") { Text(notes) }
        }
        if share.kind == "meal" {
            Section {
                DatePicker("Day", selection: $date, displayedComponents: .date)
                GroupPicker(groups: model.catalog?.mealGroups ?? [], group: $group)
                PlannedToggle(planned: $planned, ahead: Days.isAhead(Days.local(date)))
            }
        }
        Section {
            if look.mine != nil {
                AsyncButton("Update mine") { await accept(ShareAccept(update: true)) }
                AsyncButton("Add as new") { await accept(ShareAccept()) }
            } else if share.kind == "meal" {
                AsyncButton("Add to the diary") {
                    await accept(ShareAccept(day: Days.local(date), mealGroup: group.isEmpty ? nil : group,
                                             planned: planned ? true : nil))
                }
            } else {
                AsyncButton("Accept") { await accept(ShareAccept()) }
            }
            AsyncButton {
                if await model.attempt({ try await model.api.declineShare(share.id) }) { dismiss() }
            } label: {
                Text("Decline").foregroundStyle(.red)
            }
        } footer: {
            if let mine = look.mine {
                Text("You have a copy of this: \(mine.name). Update mine puts this version in its place: your own changes to it are lost and the days you logged it follow. Add as new leaves yours as it is.")
            } else if let same = look.same {
                Text("You have a food that looks the same: \(same.name)")
            }
        }
    }

    private func accept(_ accept: ShareAccept) async {
        if await model.attempt({ _ = try await model.api.acceptShare(share.id, accept) }) {
            model.diaryChanged()
            dismiss()
        }
    }

    private func load() async {
        do {
            // the meal of the same name, when the user has one
            let groups = model.catalog?.mealGroups ?? []
            group = (groups.first { $0.key == share.name || $0.name == share.name } ?? groups.first)?.key ?? ""
            look = try await model.api.lookAtShare(share.id)
        } catch {
            model.report(error)
        }
    }
}

/// Offers the user's own food or recipe, or a meal's entries, to another user of the server.
struct ShareView: View {
    @Environment(AppModel.self) private var model
    @Environment(\.dismiss) private var dismiss
    let name: String
    /// The food, or the entries of a meal.
    var food: String?
    var entries: [String]?
    @State private var shares: Shares?
    @State private var login = ""
    @State private var message = ""

    var body: some View {
        NomdNavigation {
            Form {
                Section {
                    TextField("Login", text: $login)
                        .textInputAutocapitalization(.never)
                        .autocorrectionDisabled()
                    ForEach(people, id: \.login) { person in
                        Button { login = person.login } label: {
                            HStack {
                                Text(person.name)
                                Spacer()
                                if login == person.login { Image(systemName: "checkmark") }
                            }
                        }
                    }
                } header: {
                    Text("Share with")
                } footer: {
                    Text("Type their login on this server. Those you have shared with before can also be picked here.")
                }
                Section {
                    TextField("Message", text: $message, axis: .vertical)
                } footer: {
                    Text(food == nil
                         ? "They choose the day and the meal of their diary it goes into. Foods and recipes they do not have are copied to theirs."
                         : "Once they accept, they get a copy of it as it is now: values, portions, notes and photos, a recipe with its ingredients. Foods they have already are used. Your later changes are not in their copy until you send an update.")
                }
                if !sent.isEmpty {
                    Section("Shared with") {
                        ForEach(sent, id: \.id) { share in
                            VStack(alignment: .leading, spacing: 6) {
                                Text(share.person.name)
                                Text(SharingLabels.status(share.status)).font(.caption).foregroundStyle(.secondary)
                                if share.changed == true {
                                    Text("Changed since you shared it").font(.caption).foregroundStyle(.secondary)
                                }
                                AsyncButton("Send update") { await offer(to: share.person.login) }.buttonStyle(.bordered)
                            }
                        }
                    }
                }
            }
            .navigationTitle(name)
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) { Button("Cancel") { dismiss() } }
                ToolbarItem(placement: .confirmationAction) {
                    AsyncButton("Offer") { await offer(to: login.trimmingCharacters(in: .whitespaces)) }
                        .disabled(login.trimmingCharacters(in: .whitespaces).isEmpty)
                }
            }
            .task {
                do { shares = try await model.api.shares() } catch { model.report(error) }
            }
        }
    }

    private var people: [SharePerson] { shares?.people ?? [] }

    private var sent: [Share] {
        guard let food else { return [] }
        return (shares?.sent ?? []).filter { $0.food == food }
    }

    private func offer(to login: String) async {
        let input = ShareInput(to: login, food: food, entries: entries, message: message.isEmpty ? nil : message)
        if await model.attempt({ _ = try await model.api.share(input) }) { dismiss() }
    }
}
