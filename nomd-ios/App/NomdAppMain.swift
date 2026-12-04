import NomdApp
import SwiftUI
import UIKit

@main
struct NomdAppMain: App {
    @UIApplicationDelegateAdaptor(AppDelegate.self) private var delegate

    var body: some Scene {
        WindowGroup {
            RootView(model: delegate.model)
        }
    }
}

/// Owns the session so that Health's background delivery, which launches the app without a window, finds it: the
/// observers of Apple Health are registered at every launch.
@MainActor
final class AppDelegate: NSObject, UIApplicationDelegate {
    let model = AppModel()

    func application(_ application: UIApplication,
                     didFinishLaunchingWithOptions launchOptions: [UIApplication.LaunchOptionsKey: Any]? = nil) -> Bool {
        model.health.startObserving()
        return true
    }
}
