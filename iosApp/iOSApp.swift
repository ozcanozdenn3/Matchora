import SwiftUI
import ComposeApp
import UserNotifications

final class MatchoraAppDelegate: NSObject, UIApplicationDelegate, UNUserNotificationCenterDelegate {
    func application(_ application: UIApplication, didFinishLaunchingWithOptions launchOptions: [UIApplication.LaunchOptionsKey: Any]? = nil) -> Bool {
        UIWindow.appearance().overrideUserInterfaceStyle = .light
        UNUserNotificationCenter.current().delegate = self

        if DeviceEventBridge.shared.nativeServicesEnabled {
            DispatchQueue.main.async { application.registerForRemoteNotifications() }
        }
        return true
    }

    func application(_ application: UIApplication, didRegisterForRemoteNotificationsWithDeviceToken deviceToken: Data) {
        DeviceEventBridge.shared.updatePushToken(platform: "ios", token: deviceToken.map { String(format: "%02x", $0) }.joined())
    }

    func application(_ application: UIApplication, didFailToRegisterForRemoteNotificationsWithError error: Error) {
        // Only a non-identifying error code is logged; registration is retried on the next app activation.
        print("APNs registration failed, code: \((error as NSError).code)")
    }

    func application(_ application: UIApplication, didReceiveRemoteNotification userInfo: [AnyHashable : Any], fetchCompletionHandler completionHandler: @escaping (UIBackgroundFetchResult) -> Void) {
        completionHandler(.noData)
    }

    func userNotificationCenter(_ center: UNUserNotificationCenter, willPresent notification: UNNotification, withCompletionHandler completionHandler: @escaping (UNNotificationPresentationOptions) -> Void) {
        completionHandler([.banner, .list, .sound, .badge])
    }

    func userNotificationCenter(_ center: UNUserNotificationCenter, didReceive response: UNNotificationResponse, withCompletionHandler completionHandler: @escaping () -> Void) {
        let data = response.notification.request.content.userInfo
        if let destination = data["destination"] as? String {
            DeviceEventBridge.shared.openPushNotification(
                destination: destination,
                targetId: data["targetId"] as? String ?? "",
                notificationId: data["notificationId"] as? String ?? ""
            )
        }
        completionHandler()
    }
}

@main
struct iOSApp: App {
    @UIApplicationDelegateAdaptor(MatchoraAppDelegate.self) var appDelegate
    var body: some Scene {
        WindowGroup {
            ContentView()
                .preferredColorScheme(.light)
                .ignoresSafeArea(.all)
                .onOpenURL { url in
                    DeviceEventBridge.shared.openUrl(url: url.absoluteString)
                }
        }
    }
}
