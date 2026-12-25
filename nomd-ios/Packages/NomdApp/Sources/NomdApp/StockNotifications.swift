import Foundation
import NomdClient
import NomdProtocol
import Observation
#if canImport(UserNotifications)
import UserNotifications
#endif

/// The local notifications of the inventory: food whose date comes, chilled food that still waits to be put away. Off
/// until the user turns them on; asked once, when there is something to be reminded of.
@MainActor @Observable
final class StockNotifications {
    /// The user wants them.
    private(set) var on: Bool
    /// The user was asked once (or said no): not asked again, the switch stays in the inventory's settings.
    private(set) var asked: Bool
    /// The system does not let the app notify.
    private(set) var denied = false
    private let defaults: UserDefaults
    private var last: Inventory?

    init(defaults: UserDefaults) {
        self.defaults = defaults
        on = defaults.bool(forKey: "stock.reminders")
        asked = defaults.bool(forKey: "stock.reminders.asked")
    }

    /// Whether to offer them now: never asked, and something at home has a date or waits in the warmth.
    func offer(_ inventory: Inventory) -> Bool {
        !asked && !on && inventory.items.contains { $0.until != nil || $0.waiting && $0.coldPlace != nil }
    }

    func notNow() {
        asked = true
        defaults.set(true, forKey: "stock.reminders.asked")
    }

    func turn(_ on: Bool) async {
        notNow()
        #if canImport(UserNotifications)
        if on {
            let granted = (try? await UNUserNotificationCenter.current().requestAuthorization(options: [.alert, .sound])) ?? false
            denied = !granted
            self.on = granted
        } else {
            self.on = false
        }
        defaults.set(self.on, forKey: "stock.reminders")
        if self.on, let last { plan(last) } else { clear() }
        #endif
    }

    /// Hands the reminders of the inventory to the system, in place of the ones before.
    func plan(_ inventory: Inventory) {
        last = inventory
        #if canImport(UserNotifications)
        guard on else { return }
        let center = UNUserNotificationCenter.current()
        let requests = StockReminders.plan(inventory, now: Date()).map { reminder in
            let content = UNMutableNotificationContent()
            let names = reminder.names.formatted(.list(type: .and))
            switch reminder.kind {
            case .expiring:
                content.title = String(localized: "Eat soon")
                content.body = names
            case .cold:
                content.title = String(localized: "Still to put away")
                content.body = String(localized: "It belongs in the cold: \(names)")
            }
            content.sound = .default
            let parts = Foundation.Calendar.current.dateComponents([.year, .month, .day, .hour, .minute], from: reminder.at)
            return UNNotificationRequest(identifier: reminder.id, content: content,
                                         trigger: UNCalendarNotificationTrigger(dateMatching: parts, repeats: false))
        }
        Task {
            let before = await center.pendingNotificationRequests().map(\.identifier).filter { $0.hasPrefix("stock-") }
            center.removePendingNotificationRequests(withIdentifiers: before)
            for request in requests { try? await center.add(request) }
        }
        #endif
    }

    func clear() {
        #if canImport(UserNotifications)
        Task {
            let center = UNUserNotificationCenter.current()
            let before = await center.pendingNotificationRequests().map(\.identifier).filter { $0.hasPrefix("stock-") }
            center.removePendingNotificationRequests(withIdentifiers: before)
        }
        #endif
    }
}
