import NomdClient
import NomdProtocol
import SwiftUI

/// The app: the login, then the diary, the foods and the rest.
public struct RootView: View {
    @State private var model: AppModel
    @Environment(\.scenePhase) private var scenePhase

    public init(model: AppModel? = nil) {
        _model = State(initialValue: model ?? AppModel())
    }

    public var body: some View {
        Group {
            if model.signedIn {
                MainView()
            } else {
                LoginView()
            }
        }
        .environment(model)
        .onOpenURL { model.handle(url: $0) }
        .task(id: model.pending.isEmpty) {
            // changes waiting: tried again every minute (the network may be there and the server not)
            while !model.pending.isEmpty && !Task.isCancelled {
                try? await Task.sleep(for: .seconds(60))
                await model.sendWaiting()
            }
        }
        .task(id: model.basketStatus.waiting == 0) {
            // scans and photos waiting: tried again every half a minute while the app is open
            while model.basketStatus.waiting > 0 && !Task.isCancelled {
                try? await Task.sleep(for: .seconds(30))
                model.sendBasket()
                model.sendReceipts()
            }
        }
        .task(id: model.signedIn) {
            if model.signedIn && model.catalog == nil {
                await model.loadCatalog()
            }
            if model.signedIn {
                await model.countOffers()
                model.sendBasket()
                model.sendReceipts()
                await model.lookAtInventory()
                model.health.startObserving()
                await model.health.syncIfDue()
            }
        }
        .onChange(of: scenePhase) { _, phase in
            if phase == .active && model.signedIn {
                Task {
                    await model.sendWaiting()
                    model.sendBasket()
                    model.sendReceipts()
                    await model.lookAtInventory()
                    await model.countOffers()
                    await model.health.syncIfDue()
                }
            }
        }
    }
}

struct MainView: View {
    @Environment(AppModel.self) private var model

    var body: some View {
        TabView {
            DiaryView()
                .tabItem { Label("Diary", systemImage: "book.closed") }
            FoodsView()
                .tabItem { Label("Foods", systemImage: "carrot") }
            InventoryView()
                .tabItem { Label("Inventory", systemImage: "refrigerator") }
                .badge(model.waitingFoods)
            StatisticsView()
                .tabItem { Label("Statistics", systemImage: "chart.xyaxis.line") }
            MoreView()
                .tabItem { Label("More", systemImage: "ellipsis.circle") }
                .badge(model.offersWaiting)
        }
    }
}

/// Supplements, kitchenware, bloodwork, the profile, targets and the account.
struct MoreView: View {
    @Environment(AppModel.self) private var model
    @State private var confirmSignOut = false

    var body: some View {
        NomdNavigation {
            List {
                Section {
                    NavigationLink { StacksView() } label: { Label("Supplements", systemImage: "pills") }
                    NavigationLink { CookwareListView() } label: { Label("Kitchenware", systemImage: "frying.pan") }
                    NavigationLink { WeighView() } label: { Label("Weighing calculator", systemImage: "scalemass") }
                    NavigationLink { StoredFoodView() } label: { Label("Stored food", systemImage: "refrigerator") }
                    NavigationLink { BloodworkView() } label: { Label("Bloodwork", systemImage: "drop") }
                }
                Section {
                    NavigationLink { SharingView() } label: { Label("Sharing", systemImage: "person.2") }
                        .badge(model.offersWaiting)
                }
                Section {
                    NavigationLink { ProfileView() } label: { Label("Body and daily energy", systemImage: "figure") }
                    NavigationLink { TargetsView() } label: { Label("Nutrient targets", systemImage: "target") }
                    if AppleHealth.available {
                        NavigationLink { HealthView() } label: { Label("Apple Health", systemImage: "heart.text.square") }
                    }
                }
                Section {
                    if let server = model.server {
                        ValueRow(title: "Server", value: server.host() ?? server.absoluteString)
                    }
                    Button("Log out", role: .destructive) { confirmSignOut = true }
                } footer: {
                    Text("Prompts, labels, meal groups and the administration are set up in the web.")
                }
            }
            .navigationTitle("More")
            .confirmationDialog("Log out of the server?", isPresented: $confirmSignOut, titleVisibility: .visible) {
                Button("Log out", role: .destructive) { model.signOut() }
            }
        }
    }
}

/// A navigation stack that shows the session's errors while it is the topmost screen (a sheet's, else the tab's): an
/// alert of a screen under a sheet would close the sheet.
struct NomdNavigation<Content: View>: View {
    @Environment(AppModel.self) private var model
    @ViewBuilder let content: () -> Content
    @State private var id = UUID()

    var body: some View {
        NavigationStack { content() }
            .onAppear { model.errorHosts.append(id) }
            .onDisappear { model.errorHosts.removeAll { $0 == id } }
            .overlay(alignment: .bottom) { if model.errorHosts.last == id { PassingNotice() } }
            .alert("nomd", isPresented: Binding(get: { model.error != nil && model.errorHosts.last == id },
                                                set: { if !$0 { model.error = nil } })) {
                Button("OK", role: .cancel) { model.error = nil }
            } message: {
                Text(model.error ?? "")
            }
    }
}

/// What is said in passing: it goes by itself, and nothing waits for it.
private struct PassingNotice: View {
    @Environment(AppModel.self) private var model

    var body: some View {
        ZStack {
            if let text = model.notice {
                Text(text)
                    .font(.callout)
                    .padding(.horizontal, 16)
                    .padding(.vertical, 10)
                    .background(.regularMaterial, in: RoundedRectangle(cornerRadius: 14))
                    .shadow(radius: 4, y: 1)
                    .padding()
                    .onTapGesture { model.notice = nil }
                    .transition(.opacity)
                    .task(id: text) {
                        AccessibilityNotification.Announcement(text).post()
                        try? await Task.sleep(for: .seconds(4))
                        if !Task.isCancelled { model.notice = nil }
                    }
            }
        }
        .animation(.default, value: model.notice)
    }
}
