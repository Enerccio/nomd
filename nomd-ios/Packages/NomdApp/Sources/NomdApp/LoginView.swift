import NomdClient
import NomdProtocol
import SwiftUI

/// Logs in: the server's address with the login and password, or the QR code of the server's settings (no typing), or an
/// API key.
struct LoginView: View {
    @Environment(AppModel.self) private var model
    @State private var server = ""
    @State private var username = ""
    @State private var password = ""
    @State private var key = ""
    @State private var scanning = false
    @State private var withKey = false
    @FocusState private var focus: Field?

    enum Field { case server, username, password, key }

    var body: some View {
        NomdNavigation {
            Form {
                Section {
                    VStack(alignment: .leading, spacing: 6) {
                        Text("nomd").font(.largeTitle.bold())
                        Text("Your nutrition diary, on your own server.").foregroundStyle(.secondary)
                    }
                    .listRowBackground(Color.clear)
                }
                Section {
                    Button {
                        scanning = true
                    } label: {
                        Label("Scan the server's QR code", systemImage: "qrcode.viewfinder")
                    }
                } footer: {
                    Text("In the web: Settings → API keys → Pair a device. The app logs in by itself; the camera app can open the code too.")
                }
                Section("Server") {
                    TextField("nomd.example.com or 192.168.1.5:8080", text: $server)
                        .textContentType(.URL)
                        #if os(iOS)
                        .keyboardType(.URL)
                        .textInputAutocapitalization(.never)
                        #endif
                        .autocorrectionDisabled()
                        .focused($focus, equals: .server)
                        .submitLabel(.next)
                        .onSubmit { focus = .username }
                    if let pending = model.pendingPairing {
                        AsyncButton("Pair with this server") {
                            if let url = AppModel.serverURL(server) { await model.pair(pending, server: url) }
                        }
                        .disabled(AppModel.serverURL(server) == nil)
                    }
                }
                if withKey {
                    Section {
                        SecureField("API key", text: $key)
                            .focused($focus, equals: .key)
                        AsyncButton("Log in with the key") {
                            if let url = AppModel.serverURL(server) { await model.useKey(server: url, key: key.trimmingCharacters(in: .whitespaces)) }
                        }
                        .disabled(AppModel.serverURL(server) == nil || key.isEmpty)
                    } header: {
                        Text("API key")
                    } footer: {
                        Text("A key made in the web: Settings → API keys.")
                    }
                } else {
                    Section("Account") {
                        TextField("Login", text: $username)
                            .textContentType(.username)
                            #if os(iOS)
                            .textInputAutocapitalization(.never)
                            #endif
                            .autocorrectionDisabled()
                            .focused($focus, equals: .username)
                            .submitLabel(.next)
                            .onSubmit { focus = .password }
                        SecureField("Password", text: $password)
                            .textContentType(.password)
                            .focused($focus, equals: .password)
                            .submitLabel(.go)
                            .onSubmit { Task { await logIn() } }
                        AsyncButton("Log in") { await logIn() }
                            .disabled(AppModel.serverURL(server) == nil || username.isEmpty)
                    }
                }
                Section {
                    Button(withKey ? "Log in with a password" : "Log in with an API key") { withKey.toggle() }
                        .font(.footnote)
                }
            }
            .disabled(model.loggingIn)
            // a login of any kind (the password, a key, a scanned code) puts the keyboard away
            .onChange(of: model.loggingIn) { _, running in
                if running { focus = nil }
            }
            .overlay {
                if model.loggingIn {
                    ProgressView("Logging in…").padding().background(.regularMaterial, in: RoundedRectangle(cornerRadius: 12))
                }
            }
            .onAppear {
                if server.isEmpty, let known = model.server { server = known.absoluteString }
            }
            .sheet(isPresented: $scanning) {
                #if canImport(UIKit)
                CodeScanner(kind: .qr) { text in
                    if let link = PairingLink(text) {
                        Task { await model.pair(link, server: AppModel.serverURL(server)) }
                    } else {
                        model.error = String(localized: "That is not the pairing code of a nomd server.")
                    }
                }
                #endif
            }
        }
    }

    private func logIn() async {
        guard let url = AppModel.serverURL(server), !username.isEmpty else { return }
        await model.logIn(server: url, username: username.trimmingCharacters(in: .whitespaces), password: password)
        if model.signedIn { password = "" }
    }
}
