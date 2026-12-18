import Foundation
import SwiftUI

/// What is being edited and not saved yet, kept in files as it is typed, so nothing is lost when the system stops the app
/// in the background. A draft is kept with the value its editor started from (its base): it comes back only into an editor
/// that starts from the same value, so a food changed meanwhile elsewhere is not overwritten by an old draft.
/// Saving or cancelling forgets it.
@MainActor
enum Drafts {
    /// The folder of the server signed in to, set by `AppModel`.
    static var folder: URL?

    private struct Envelope<Value: Codable>: Codable {
        var key: String
        var title: String
        var base: Value
        var value: Value
        var saved: Date
    }

    /// What a list of drafts shows of one.
    struct Info: Codable, Identifiable {
        var key: String
        var title: String
        var saved: Date
        var id: String { key }
    }

    /// The folder of a server's drafts.
    static func folder(for server: URL) -> URL? {
        guard let support = FileManager.default.urls(for: .applicationSupportDirectory, in: .userDomainMask).first else { return nil }
        let name = (server.host() ?? "server") + "-" + String(server.port ?? 0) + server.path().replacingOccurrences(of: "/", with: "_")
        return support.appendingPathComponent("drafts", isDirectory: true).appendingPathComponent(name, isDirectory: true)
    }

    private static func file(_ key: String) -> URL? {
        let name = key.map { $0.isLetter || $0.isNumber || $0 == "-" ? String($0) : "_" }.joined()
        return folder?.appendingPathComponent(name + ".json")
    }

    /// The draft of an editor that starts from `base`, if one was kept from that same start.
    static func load<Value: Codable & Equatable>(_ key: String, base: Value) -> Value? {
        guard let file = file(key), let data = try? Data(contentsOf: file),
              let envelope = try? JSONDecoder().decode(Envelope<Value>.self, from: data) else { return nil }
        return envelope.key == key && envelope.base == base ? envelope.value : nil
    }

    static func save<Value: Codable>(_ key: String, title: String, base: Value, value: Value) {
        guard let folder, let file = file(key) else { return }
        let envelope = Envelope(key: key, title: title, base: base, value: value, saved: Date())
        guard let data = try? JSONEncoder().encode(envelope) else { return }
        try? FileManager.default.createDirectory(at: folder, withIntermediateDirectories: true)
        try? data.write(to: file, options: [.atomic, .completeFileProtectionUntilFirstUserAuthentication])
    }

    static func remove(_ key: String) {
        guard let file = file(key) else { return }
        try? FileManager.default.removeItem(at: file)
    }

    /// The drafts whose keys start with `prefix`, the latest first.
    static func list(_ prefix: String) -> [Info] {
        guard let folder, let files = try? FileManager.default.contentsOfDirectory(at: folder, includingPropertiesForKeys: nil) else { return [] }
        return files.compactMap { file in
            guard let data = try? Data(contentsOf: file), let info = try? JSONDecoder().decode(Info.self, from: data),
                  info.key.hasPrefix(prefix) else { return nil }
            return info
        }
        .sorted { $0.saved > $1.saved }
    }

    /// Forgets every draft of the server (signing out).
    static func clear() {
        guard let folder else { return }
        try? FileManager.default.removeItem(at: folder)
    }
}

/// Keeps an editor's value as a draft while it differs from where the editor started, and brings a kept draft back when
/// the editor opens, saying so with a way to throw it away.
private struct KeepsDraft<Value: Codable & Equatable>: ViewModifier {
    let key: String
    let title: String
    let value: Value
    let restore: (Value) -> Void
    @State private var base: Value?
    @State private var restored = false

    func body(content: Content) -> some View {
        content
            .safeAreaInset(edge: .top, spacing: 0) {
                if restored {
                    HStack {
                        Label("Restored where you left off", systemImage: "arrow.counterclockwise")
                            .font(.callout)
                        Spacer()
                        Button("Discard", role: .destructive) {
                            restored = false
                            if let base { restore(base) }
                            Drafts.remove(key)
                        }
                        .font(.callout)
                    }
                    .padding(.horizontal)
                    .padding(.vertical, 8)
                    .background(.bar)
                }
            }
            .onAppear {
                guard base == nil else { return }
                base = value
                if let draft = Drafts.load(key, base: value), draft != value {
                    restore(draft)
                    restored = true
                }
            }
            .onChange(of: value) { _, now in
                guard let base else { return }
                if now == base {
                    Drafts.remove(key)
                    restored = false
                } else {
                    Drafts.save(key, title: title, base: base, value: now)
                }
            }
    }
}

extension View {
    /// Keeps `value` (the editor's fields) as the draft `key` while it is not saved; `restore` puts a kept draft back
    /// into the fields. The editor calls `Drafts.remove(key)` when it saves or cancels.
    func keepsDraft<Value: Codable & Equatable>(_ key: String, title: String, value: Value,
                                                restore: @escaping (Value) -> Void) -> some View {
        modifier(KeepsDraft(key: key, title: title, value: value, restore: restore))
    }
}
